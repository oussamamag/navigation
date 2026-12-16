package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.ReportDraftResponse;
import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.ApronSeverity;
import com.navigation.apron.service.ApronService;
import com.navigation.apron.web.ApronDtos.ApronDailyReportData;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

/**
 * SPEC §8.8 "aide à la rédaction de rapports": the draft narrative must be grounded strictly in
 * the real apron movements/log data for the day (SPEC §6.2) — never inventing a flight number,
 * time or event not present in {@link ApronService#dailyReportData}. This is a DRAFT: it must
 * never be confused with the actual published CSV/PDF/Excel report.
 */
@ExtendWith(MockitoExtension.class)
class ReportDraftServiceTest {

  @Mock private ApronService apronService;
  @Mock private AiConversationRepository conversations;
  @Mock(answer = Answers.RETURNS_DEEP_STUBS) private ChatClient chatClient;

  private AiService aiService;
  private ReportDraftService service;

  @BeforeEach
  void setUp() {
    ChatClient.Builder builder = mock(ChatClient.Builder.class);
    when(builder.build()).thenReturn(chatClient);
    aiService = mock(AiService.class);
    when(aiService.provider()).thenReturn("ollama");
    when(aiService.model()).thenReturn("qwen2.5:0.5b");
    when(conversations.save(any(AiConversation.class))).thenAnswer(inv -> inv.getArgument(0));

    service = new ReportDraftService(apronService, builder, aiService, conversations);
  }

  private static ApronLogResponse entry(String flightNumber, String message) {
    return new ApronLogResponse(
        UUID.randomUUID(), ApronLogCategory.COORDINATION, ApronSeverity.INFO, message,
        flightNumber, "piste1", Instant.parse("2026-11-07T08:15:00Z"),
        null, null, null, null, null, null, null, null);
  }

  // --- réponse progressive ----------------------------------------------------

  @Test
  void streamedDraftSendsMetaThenTokensThenDoneAndRecordsTheFullText() {
    LocalDate day = LocalDate.of(2026, 11, 7);
    when(apronService.dailyReportData(day)).thenReturn(new ApronDailyReportData(
        day, 5, List.of(entry("AH1000", "Retard carburant"))));
    when(chatClient.prompt().system(anyString()).user(anyString()).stream().content())
        .thenReturn(reactor.core.publisher.Flux.just("5 mouvements ; ", "retard sur AH1000."));
    List<java.util.Map<String, Object>> events = new java.util.ArrayList<>();

    service.streamDraft(day, "piste1", events::add);

    assertThat(events).extracting(e -> e.get("type"))
        .containsExactly("meta", "token", "token", "done");
    assertThat(events.get(0).get("movements")).isEqualTo(5L);
    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    assertThat(captor.getValue().getAnswer()).isEqualTo("5 mouvements ; retard sur AH1000.");
    assertThat(captor.getValue().getContext()).contains("AH1000");
  }

  // --- happy path -------------------------------------------------------------

  @Test
  void draftsANarrativeGroundedInTheRealLogData() {
    LocalDate day = LocalDate.of(2026, 11, 7);
    ApronDailyReportData data = new ApronDailyReportData(
        day, 5, List.of(entry("AH1000", "Retard carburant")));
    when(apronService.dailyReportData(day)).thenReturn(data);
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("5 mouvements programmés ; un retard carburant signalé sur AH1000.");

    ReportDraftResponse res = service.draftApronReport(day, "piste1");

    assertThat(res.movements()).isEqualTo(5);
    assertThat(res.entryCount()).isEqualTo(1);
    assertThat(res.draft()).contains("AH1000");

    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    AiConversation saved = captor.getValue();
    assertThat(saved.getKind()).isEqualTo("REPORT_DRAFT");
    assertThat(saved.getActor()).isEqualTo("piste1");
    // Traceability: the exact data handed to the model is persisted (SPEC §6.2 rule 4).
    assertThat(saved.getContext()).contains("Mouvements programmés : 5").contains("AH1000")
        .contains("Retard carburant");
  }

  // --- grounding: the prompt mentions only entries that really exist -------------

  @Test
  void groundedPromptMentionsOnlyTheRealEntries() {
    LocalDate day = LocalDate.of(2026, 11, 7);
    ApronDailyReportData data = new ApronDailyReportData(day, 2, List.of(
        entry("AH1000", "Retard carburant"), entry(null, "Observation piste humide")));
    when(apronService.dailyReportData(day)).thenReturn(data);
    ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
    when(chatClient.prompt().system(anyString()).user(userPrompt.capture()).call().content())
        .thenReturn("draft");

    service.draftApronReport(day, "piste1");

    String sentToModel = userPrompt.getValue();
    assertThat(sentToModel).contains("Mouvements programmés : 2");
    assertThat(sentToModel).contains("AH1000").contains("Retard carburant");
    assertThat(sentToModel).contains("Observation piste humide");
    // Nothing invented: no other flight number or log message appears in the grounding payload.
    assertThat(sentToModel).doesNotContain("AH2000");
  }

  @Test
  void emptyDayStillGroundsOnTheRealZeroCounts() {
    LocalDate day = LocalDate.of(2026, 11, 7);
    when(apronService.dailyReportData(day)).thenReturn(new ApronDailyReportData(day, 0, List.of()));
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("Rien à signaler pour cette journée.");

    ReportDraftResponse res = service.draftApronReport(day, "piste1");

    assertThat(res.movements()).isZero();
    assertThat(res.entryCount()).isZero();
    assertThat(res.draft()).isEqualTo("Rien à signaler pour cette journée.");
  }
}
