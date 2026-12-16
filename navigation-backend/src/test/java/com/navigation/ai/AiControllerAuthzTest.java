package com.navigation.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.ai.rag.DocumentClassificationService;
import com.navigation.ai.rag.DocumentIndexer;
import com.navigation.ai.rag.DocumentSummaryService;
import com.navigation.ai.rag.RagDtos.AskResponse;
import com.navigation.ai.rag.RagDtos.ClassificationSuggestion;
import com.navigation.ai.rag.RagDtos.ReportDraftResponse;
import com.navigation.ai.rag.RagDtos.StatsInsightResponse;
import com.navigation.ai.rag.RagService;
import com.navigation.ai.rag.ReportDraftService;
import com.navigation.ai.rag.StatsInsightService;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * SPEC §8.8 new AI endpoints (report draft, stats insight, classification suggestion, broader
 * synthesis) sit behind the same permission as the equivalent read/write they draw on — verified
 * with the real {@link NavigationPermissionEvaluator}, no web/DB context, mirroring
 * {@code ApronReportExportAuthzTest} / {@code StatisticsExportAuthzTest}.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AiControllerAuthzTest.TestConfig.class)
class AiControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AiService aiService() {
      return mock(AiService.class);
    }

    @Bean
    RagService ragService() {
      return mock(RagService.class);
    }

    @Bean
    DocumentIndexer documentIndexer() {
      return mock(DocumentIndexer.class);
    }

    @Bean
    DocumentSummaryService documentSummaryService() {
      return mock(DocumentSummaryService.class);
    }

    @Bean
    ReportDraftService reportDraftService() {
      return mock(ReportDraftService.class);
    }

    @Bean
    StatsInsightService statsInsightService() {
      return mock(StatsInsightService.class);
    }

    @Bean
    DocumentClassificationService documentClassificationService() {
      return mock(DocumentClassificationService.class);
    }

    @Bean
    com.navigation.ai.rag.ConversationHistoryService conversationHistoryService() {
      return mock(com.navigation.ai.rag.ConversationHistoryService.class);
    }

    @Bean
    com.navigation.ai.rag.KeyInfoService keyInfoService() {
      return mock(com.navigation.ai.rag.KeyInfoService.class);
    }

    @Bean
    com.navigation.documents.repository.DocumentRepository documentRepository() {
      return mock(com.navigation.documents.repository.DocumentRepository.class);
    }

    @Bean("docVisibility")
    com.navigation.security.rbac.DocumentVisibility docVisibility(
        com.navigation.documents.repository.DocumentRepository docs) {
      return new com.navigation.security.rbac.DocumentVisibility(docs,
          mock(com.navigation.documents.repository.ValidationDelegationRepository.class));
    }

    @Bean
    AiController aiController(AiService aiService, RagService ragService,
        DocumentIndexer documentIndexer, DocumentSummaryService documentSummaryService,
        ReportDraftService reportDraftService, StatsInsightService statsInsightService,
        DocumentClassificationService documentClassificationService,
        com.navigation.ai.rag.KeyInfoService keyInfoService,
        com.navigation.ai.rag.ConversationHistoryService conversationHistoryService) {
      return new AiController(aiService, ragService, documentIndexer, documentSummaryService,
          reportDraftService, statsInsightService, documentClassificationService,
          keyInfoService, conversationHistoryService,
          new com.fasterxml.jackson.databind.ObjectMapper());
    }
  }

  @Autowired private AiController controller;
  @Autowired private RagService ragService;
  @Autowired private ReportDraftService reportDraftService;
  @Autowired private StatsInsightService statsInsightService;
  @Autowired private DocumentClassificationService classificationService;

  /**
   * {@code Principal} the controller methods take to resolve the acting user — independent of
   * the {@code Authentication} that {@code @WithMockUser} puts in the security context for
   * {@code @PreAuthorize} to evaluate.
   */
  private static java.security.Principal principal(String name) {
    return () -> name;
  }

  // --- streamed variants: same permission as their non-streamed route ----------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void streamedSummaryDeniedWithoutDocumentsRead() {
    assertThatThrownBy(() -> controller.summarizeDocumentStream(UUID.randomUUID(), principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void streamedReportDraftDeniedWithoutApronRead() {
    assertThatThrownBy(() -> controller.draftApronReportStream(null, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void streamedStatisticsInsightDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.statisticsInsightStream(null, null, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"DOCUMENTS:READ", "APRON:READ", "STATISTICS:READ"})
  void streamedVariantsAllowedWithTheirPermission() {
    assertThat(controller.summarizeDocumentStream(UUID.randomUUID(), principal("u1"))
        .getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(controller.draftApronReportStream(null, principal("u1"))
        .getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(controller.statisticsInsightStream(null, null, principal("u1"))
        .getStatusCode().is2xxSuccessful()).isTrue();
  }

  // --- conversations: DOCUMENTS:READ, like the assistant itself ------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void myConversationsDeniedWithoutDocumentsRead() {
    assertThatThrownBy(() -> controller.myThreads(principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> controller.myThread(UUID.randomUUID(), principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void myConversationsAllowedWithDocumentsRead() {
    controller.myThreads(principal("u1"));
    controller.myThread(UUID.randomUUID(), principal("u1"));
  }

  // --- key-info: DOCUMENTS:READ, like reading the document ------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void keyInfoDeniedWithoutDocumentsRead() {
    assertThatThrownBy(() -> controller.keyInfo(UUID.randomUUID(), principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void keyInfoAllowedWithDocumentsRead() {
    controller.keyInfo(UUID.randomUUID(), principal("u1"));
  }

  @Autowired private com.navigation.documents.repository.DocumentRepository documentRepository;

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void generationSlotIsReleasedAfterEachStreamedAnswer() throws Exception {
    // Plus de demandes successives que de places : chaque place doit être rendue en fin de réponse,
    // sinon l'assistant finirait par répondre « occupé » à tout le monde.
    for (int i = 0; i < AiController.MAX_CONCURRENT_GENERATIONS + 3; i++) {
      var out = new java.io.ByteArrayOutputStream();
      controller.summarizeDocumentStream(UUID.randomUUID(), principal("u1")).getBody().writeTo(out);
      assertThat(out.toString(java.nio.charset.StandardCharsets.UTF_8))
          .doesNotContain("autres demandes");
    }
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void readerCannotSummarizeOrExtractADraft() {
    // Même règle que l'ouverture du document : un brouillon est réservé aux auteurs et validateurs.
    UUID draftId = UUID.randomUUID();
    var draft = new com.navigation.documents.domain.Document();
    draft.setValidationState(com.navigation.documents.domain.ValidationState.DRAFT);
    org.mockito.Mockito.when(documentRepository.findById(draftId))
        .thenReturn(java.util.Optional.of(draft));
    assertThatThrownBy(() -> controller.keyInfo(draftId, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> controller.summarizeDocument(draftId, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> controller.summarizeDocumentStream(draftId, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  // --- ask/stream: DOCUMENTS:READ, same as /ask ----------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void askStreamDeniedWithoutDocumentsRead() {
    var req = new AiController.StreamRequest("Quand lève-t-on les LVP ?", false, null);
    assertThatThrownBy(() -> controller.askStream(req, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void askStreamAllowedWithDocumentsReadAndNotBufferedByNginx() {
    var req = new AiController.StreamRequest("Quand lève-t-on les LVP ?", false, null);
    var res = controller.askStream(req, principal("u1"));
    assertThat(res.getStatusCode().is2xxSuccessful()).isTrue();
    assertThat(res.getHeaders().getFirst("X-Accel-Buffering")).isEqualTo("no");
    assertThat(res.getHeaders().getContentType().toString()).isEqualTo("application/x-ndjson");
  }

  // --- synthesize: DOCUMENTS:READ, same as /ask --------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void synthesizeDeniedWithoutDocumentsRead() {
    var req = new AiController.SynthesizeRequest("NOTAM");
    assertThatThrownBy(() -> controller.synthesize(req, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void synthesizeAllowedWithDocumentsRead() {
    var req = new AiController.SynthesizeRequest("NOTAM");
    AskResponse expected = new AskResponse(UUID.randomUUID(), "synthèse", List.of(), "ollama", "m");
    when(ragService.synthesize("NOTAM", "u1")).thenReturn(expected);

    AskResponse res = controller.synthesize(req, principal("u1"));

    assertThat(res).isEqualTo(expected);
  }

  // --- classify (new upload): DOCUMENTS:CREATE, same as creating a document ------

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void classifyUploadDeniedWithoutDocumentsCreate() {
    var file = new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes());
    assertThatThrownBy(() -> controller.classifyUpload("Titre", file, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:CREATE")
  void classifyUploadAllowedWithDocumentsCreate() {
    var file = new MockMultipartFile("file", "a.txt", "text/plain", "x".getBytes());
    ClassificationSuggestion expected =
        new ClassificationSuggestion(UUID.randomUUID(), "AIP", "Info aéro", "motif", true, "ollama", "m");
    when(classificationService.classifyUpload(any(), any(), anyString())).thenReturn(expected);

    ClassificationSuggestion res = controller.classifyUpload("Titre", file, principal("u1"));

    assertThat(res).isEqualTo(expected);
  }

  // --- classify (existing document): DOCUMENTS:UPDATE, same as editing metadata --

  @Test
  @WithMockUser(authorities = "DOCUMENTS:READ")
  void classifyExistingDeniedWithoutDocumentsUpdate() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> controller.classifyExisting(id, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "DOCUMENTS:UPDATE")
  void classifyExistingAllowedWithDocumentsUpdate() {
    UUID id = UUID.randomUUID();
    ClassificationSuggestion expected =
        new ClassificationSuggestion(UUID.randomUUID(), "AIP", "Info aéro", "motif", true, "ollama", "m");
    when(classificationService.classifyExisting(eq(id), anyString())).thenReturn(expected);

    ClassificationSuggestion res = controller.classifyExisting(id, principal("u1"));

    assertThat(res).isEqualTo(expected);
  }

  // --- apron report draft: APRON:READ, same as the report exports ---------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void draftApronReportDeniedWithoutApronRead() {
    assertThatThrownBy(() -> controller.draftApronReport(null, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "APRON:READ")
  void draftApronReportAllowedWithApronRead() {
    LocalDate day = LocalDate.of(2026, 11, 7);
    ReportDraftResponse expected =
        new ReportDraftResponse(UUID.randomUUID(), day, 3, 1, "brouillon", "ollama", "m");
    when(reportDraftService.draftApronReport(day, "u1")).thenReturn(expected);

    ReportDraftResponse res = controller.draftApronReport(day, principal("u1"));

    assertThat(res).isEqualTo(expected);
  }

  // --- statistics insight: STATISTICS:READ, same as /overview (not EXPORT) ------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void statisticsInsightDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.statisticsInsight(null, null, principal("u1")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void statisticsInsightAllowedWithStatisticsRead() {
    StatsInsightResponse expected =
        new StatsInsightResponse(UUID.randomUUID(), null, null, "analyse", "ollama", "m");
    when(statsInsightService.insight(null, null, "u1")).thenReturn(expected);

    StatsInsightResponse res = controller.statisticsInsight(null, null, principal("u1"));

    assertThat(res).isEqualTo(expected);
  }
}
