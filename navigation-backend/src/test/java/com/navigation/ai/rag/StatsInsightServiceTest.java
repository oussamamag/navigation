package com.navigation.ai.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.ai.AiService;
import com.navigation.ai.rag.RagDtos.StatsInsightResponse;
import com.navigation.statistics.service.StatisticsService;
import com.navigation.statistics.web.StatisticsDtos.CategoryCount;
import com.navigation.statistics.web.StatisticsDtos.Overview;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

/**
 * SPEC §8.8 "aide à l'analyse statistique" / SPEC §6.2 grounding rule: the narrative must be built
 * ONLY from the real aggregated figures returned by {@link StatisticsService#overview}, never a
 * free-form request the model could embellish. The {@code groundedPromptContainsOnlyRealFigures}
 * test below captures the exact text sent to the LLM and checks it against the known fixture
 * numbers, mirroring how the RAG chat's grounding would be tested (prompt built from retrieved
 * data only).
 */
@ExtendWith(MockitoExtension.class)
class StatsInsightServiceTest {

  @Mock private StatisticsService statisticsService;
  @Mock private AiConversationRepository conversations;
  @Mock(answer = Answers.RETURNS_DEEP_STUBS) private ChatClient chatClient;

  private AiService aiService;
  private StatsInsightService service;

  @BeforeEach
  void setUp() {
    ChatClient.Builder builder = mock(ChatClient.Builder.class);
    when(builder.build()).thenReturn(chatClient);
    aiService = mock(AiService.class);
    when(aiService.provider()).thenReturn("ollama");
    when(aiService.model()).thenReturn("qwen2.5:0.5b");
    when(conversations.save(any(AiConversation.class))).thenAnswer(inv -> inv.getArgument(0));

    service = new StatsInsightService(statisticsService, builder, aiService, conversations);
  }

  private static Overview overviewOf(long total, long delayed, long cancelled, double delayPct,
      double avgDelay, double cancelPct) {
    return new Overview(
        total, delayed, cancelled, delayPct, avgDelay, cancelPct, 2,
        List.of(new CategoryCount("DELAYED", delayed), new CategoryCount("LANDED", total - delayed - cancelled)),
        List.of(new CategoryCount("A320", total)),
        List.of(new CategoryCount("AH", total)),
        List.of(new CategoryCount("08", total)),
        List.of(new CategoryCount("2026-11", total)),
        List.of(new CategoryCount("DAAG", total)),
        List.of(new CategoryCount("LFPG", total)));
  }

  // --- happy path -------------------------------------------------------------

  @Test
  void draftsAnInsightGroundedInTheRealFigures() {
    Overview overview = overviewOf(10, 3, 1, 30.0, 22.5, 10.0);
    when(statisticsService.overview(any(), any())).thenReturn(overview);
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("12 % de retard notable sur la période.");

    StatsInsightResponse res = service.insight(null, null, "sup1");

    assertThat(res.insight()).isEqualTo("12 % de retard notable sur la période.");
    assertThat(res.provider()).isEqualTo("ollama");
    assertThat(res.model()).isEqualTo("qwen2.5:0.5b");

    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    AiConversation saved = captor.getValue();
    assertThat(saved.getKind()).isEqualTo("STATS_INSIGHT");
    assertThat(saved.getActor()).isEqualTo("sup1");
    assertThat(saved.getAnswer()).isEqualTo("12 % de retard notable sur la période.");
    // Traceability (SPEC §6.2 rule 4): the exact grounding data is persisted alongside the answer.
    assertThat(saved.getContext()).contains("Vols au total : 10").contains("Annulés : 1 (10.0 %)");
  }

  // --- grounding: the prompt contains ONLY the real figures, nothing free-form ----

  @Test
  void groundedPromptContainsOnlyRealFiguresNoFreeAssociation() {
    Overview overview = overviewOf(42, 7, 2, 16.7, 11.0, 4.8);
    when(statisticsService.overview(any(), any())).thenReturn(overview);
    ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
    when(chatClient.prompt().system(anyString()).user(userPrompt.capture()).call().content())
        .thenReturn("narrative");

    service.insight(Instant.parse("2026-11-01T00:00:00Z"), Instant.parse("2026-11-07T00:00:00Z"), "sup1");

    String sentToModel = userPrompt.getValue();
    // Every figure quoted must come straight from the Overview fixture — no other numbers —
    // placed in the data zone (prompt-injection defense, see PromptSafety).
    assertThat(sentToModel).isEqualTo(PromptSafety.wrap(StatsInsightService.buildContext(overview)));
    assertThat(sentToModel).contains("Vols au total : 42");
    assertThat(sentToModel).contains("Retardés : 7 (16.7 %)");
    assertThat(sentToModel).contains("Annulés : 2 (4.8 %)");
    assertThat(sentToModel).contains("Compagnies distinctes : 2");
    // No instruction text, no placeholder, no unrelated content leaks into the grounding payload.
    assertThat(sentToModel).doesNotContain("invente").doesNotContain("imagine");
  }

  @Test
  void emptyDatasetStillProducesAGroundedEmptyContext() {
    Overview empty = new Overview(0, 0, 0, 0.0, 0.0, 0.0, 0,
        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    when(statisticsService.overview(any(), any())).thenReturn(empty);
    when(chatClient.prompt().system(anyString()).user(anyString()).call().content())
        .thenReturn("Aucun trafic à analyser pour cette période.");

    StatsInsightResponse res = service.insight(null, null, "sup1");

    assertThat(res.insight()).isEqualTo("Aucun trafic à analyser pour cette période.");
    ArgumentCaptor<AiConversation> captor = ArgumentCaptor.forClass(AiConversation.class);
    verify(conversations).save(captor.capture());
    assertThat(captor.getValue().getContext()).contains("Vols au total : 0");
  }
}
