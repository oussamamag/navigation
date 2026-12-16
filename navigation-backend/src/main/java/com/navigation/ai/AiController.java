package com.navigation.ai;

import com.navigation.ai.rag.ConversationHistoryService;
import com.navigation.ai.rag.DocumentClassificationService;
import com.navigation.ai.rag.DocumentIndexer;
import com.navigation.ai.rag.DocumentSummaryService;
import com.navigation.ai.rag.KeyInfoService;
import com.navigation.ai.rag.RagDtos.AskResponse;
import com.navigation.ai.rag.RagDtos.ClassificationSuggestion;
import com.navigation.ai.rag.RagDtos.KeyInfoResponse;
import com.navigation.ai.rag.RagDtos.ReportDraftResponse;
import com.navigation.ai.rag.RagDtos.StatsInsightResponse;
import com.navigation.ai.rag.RagDtos.SummaryResponse;
import com.navigation.ai.rag.RagDtos.ThreadExchange;
import com.navigation.ai.rag.RagDtos.ThreadSummary;
import com.navigation.ai.rag.RagService;
import com.navigation.ai.rag.ReportDraftService;
import com.navigation.ai.rag.StatsInsightService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.navigation.common.exception.NotFoundException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * AI assistant endpoints (SPEC §8.8). {@code /ask} is the governed RAG assistant: grounded, cited,
 * traceable, and gated by DOCUMENTS:READ so users who can't read documents can't retrieve them.
 */
@Slf4j
@Tag(name = "AI")
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

  private final AiService aiService;
  private final RagService ragService;
  private final DocumentIndexer documentIndexer;
  private final DocumentSummaryService summaryService;
  private final ReportDraftService reportDraftService;
  private final StatsInsightService statsInsightService;
  private final DocumentClassificationService classificationService;
  private final KeyInfoService keyInfoService;
  private final ConversationHistoryService historyService;
  private final ObjectMapper objectMapper;

  public record AiInfo(String provider, String model) {}

  public record AskRequest(@NotBlank @Size(max = 2000) String question) {}

  public record SynthesizeRequest(@NotBlank @Size(max = 200) String topic) {}

  @Operation(summary = "Which LLM provider/model is active")
  @GetMapping("/info")
  @PreAuthorize("isAuthenticated()")
  public AiInfo info() {
    return new AiInfo(aiService.provider(), aiService.model());
  }

  @Operation(summary = "Ask the RAG assistant — grounded in the documents, with cited sources")
  @PostMapping("/ask")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public AskResponse ask(@Valid @RequestBody AskRequest request, Principal principal) {
    return ragService.ask(request.question(), principal.getName());
  }

  public record StreamRequest(
      @NotBlank @Size(max = 2000) String question, boolean synthesis, UUID threadId) {}

  /**
   * Same governed RAG answer as {@code /ask} (or {@code /documents/synthesize} when
   * {@code synthesis} is true), streamed as it is generated: one JSON object per line (NDJSON) —
   * {@code meta} (sources, model), then {@code token} pieces, then {@code done} (conversation id),
   * or {@code error}. {@code X-Accel-Buffering: no} tells NGINX (Ingress) not to buffer it.
   */
  @Operation(summary = "Ask the RAG assistant with a progressive (word-by-word) answer, NDJSON")
  @PostMapping(value = "/ask/stream", produces = "application/x-ndjson")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public ResponseEntity<StreamingResponseBody> askStream(
      @Valid @RequestBody StreamRequest request, Principal principal) {
    if (request.synthesis() && request.question().length() > 200) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sujet de synthèse trop long (200 max).");
    }
    String actor = principal.getName();
    return ndjson(sink ->
        ragService.stream(request.question(), request.synthesis(), actor, request.threadId(), sink));
  }

  @Operation(summary = "My assistant conversations (newest first) — only the caller's own")
  @GetMapping("/threads")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public java.util.List<ThreadSummary> myThreads(Principal principal) {
    return historyService.threadsOf(principal.getName());
  }

  @Operation(summary = "Reopen one of my conversations: its exchanges with their cited sources")
  @GetMapping("/threads/{threadId}")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public java.util.List<ThreadExchange> myThread(@PathVariable UUID threadId, Principal principal) {
    return historyService.thread(threadId, principal.getName());
  }

  @Operation(summary = "Summarize a document, streamed word by word (NDJSON)")
  @PostMapping(value = "/documents/{documentId}/summary/stream", produces = "application/x-ndjson")
  @PreAuthorize("hasPermission('DOCUMENTS','READ') and @docVisibility.canRead(#documentId, authentication)")
  public ResponseEntity<StreamingResponseBody> summarizeDocumentStream(
      @PathVariable UUID documentId, Principal principal) {
    String actor = principal.getName();
    return ndjson(sink -> summaryService.streamSummary(documentId, actor, sink));
  }

  @Operation(summary = "Draft the apron daily report narrative, streamed word by word (NDJSON)")
  @PostMapping(value = "/apron/report-draft/stream", produces = "application/x-ndjson")
  @PreAuthorize("hasPermission('APRON','READ')")
  public ResponseEntity<StreamingResponseBody> draftApronReportStream(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      Principal principal) {
    String actor = principal.getName();
    return ndjson(sink -> reportDraftService.streamDraft(date, actor, sink));
  }

  @Operation(summary = "Narrative analysis of traffic statistics, streamed word by word (NDJSON)")
  @PostMapping(value = "/statistics/insight/stream", produces = "application/x-ndjson")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public ResponseEntity<StreamingResponseBody> statisticsInsightStream(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      Principal principal) {
    String actor = principal.getName();
    return ndjson(sink -> statsInsightService.streamInsight(from, to, actor, sink));
  }

  /**
   * Common NDJSON streaming response: one JSON event per line, flushed immediately;
   * {@code X-Accel-Buffering: no} keeps NGINX (Ingress) from buffering it. A failure after the
   * response has started is reported as an {@code error} event (the HTTP status is already sent).
   */
  /**
   * Générations IA simultanées au plus. Le modèle tourne sur le processeur du nœud de contrôle,
   * qui porte aussi etcd : sans limite, une rafale de questions (ou un script) saturerait le nœud
   * et ralentirait tout le cluster. Au-delà, la demande est refusée tout de suite avec un message
   * clair au lieu de s'empiler.
   */
  static final int MAX_CONCURRENT_GENERATIONS = 2;

  private final java.util.concurrent.Semaphore generationSlots =
      new java.util.concurrent.Semaphore(MAX_CONCURRENT_GENERATIONS);

  private ResponseEntity<StreamingResponseBody> ndjson(
      java.util.function.Consumer<RagService.StreamSink> work) {
    StreamingResponseBody body = out -> {
      RagService.StreamSink sink = event -> {
        try {
          out.write(objectMapper.writeValueAsBytes(event));
          out.write('\n');
          out.flush();
        } catch (IOException e) {
          throw new UncheckedIOException(e);
        }
      };
      if (!generationSlots.tryAcquire()) {
        sink.send(Map.of("type", "error", "message",
            "L'assistant traite déjà d'autres demandes. Réessayez dans quelques instants."));
        return;
      }
      try {
        work.accept(sink);
      } catch (UncheckedIOException e) {
        log.info("Réponse IA progressive interrompue par le client : {}", e.getMessage());
      } catch (NotFoundException e) {
        sink.send(Map.of("type", "error", "message", "Élément introuvable."));
      } catch (RuntimeException e) {
        log.warn("Réponse IA progressive en échec : {}", e.getMessage());
        sink.send(Map.of("type", "error", "message", "Le service IA est momentanément indisponible."));
      } finally {
        generationSlots.release();
      }
    };
    return ResponseEntity.ok()
        .header("X-Accel-Buffering", "no")
        .header(HttpHeaders.CACHE_CONTROL, "no-cache")
        .contentType(MediaType.parseMediaType("application/x-ndjson"))
        .body(body);
  }

  @Operation(summary = "Summarize a single document — grounded strictly in its own text")
  @PostMapping("/documents/{documentId}/summary")
  @PreAuthorize("hasPermission('DOCUMENTS','READ') and @docVisibility.canRead(#documentId, authentication)")
  public SummaryResponse summarizeDocument(@PathVariable UUID documentId, Principal principal) {
    return summaryService.summarize(documentId, principal.getName());
  }

  @Operation(summary = "Key information of a document (references, runways, times, periods, "
      + "thresholds, frequencies) — rule-based extraction, each value with its source excerpt")
  @PostMapping("/documents/{documentId}/key-info")
  @PreAuthorize("hasPermission('DOCUMENTS','READ') and @docVisibility.canRead(#documentId, authentication)")
  public KeyInfoResponse keyInfo(@PathVariable UUID documentId, Principal principal) {
    return keyInfoService.extract(documentId, principal.getName());
  }

  @Operation(summary = "Re-index all documents into the vector store")
  @PostMapping("/reindex")
  @PreAuthorize("hasPermission('DOCUMENTS','UPDATE')")
  public Map<String, Integer> reindex() {
    return Map.of("indexed", documentIndexer.reindexAll());
  }

  @Operation(summary = "Synthesize what the documentation says about a topic, across multiple "
      + "sources — broader than /ask (more retrieved excerpts), same grounding/citation discipline")
  @PostMapping("/documents/synthesize")
  @PreAuthorize("hasPermission('DOCUMENTS','READ')")
  public AskResponse synthesize(@Valid @RequestBody SynthesizeRequest request, Principal principal) {
    return ragService.synthesize(request.topic(), principal.getName());
  }

  @Operation(summary = "Suggest a document category for a not-yet-created document, from the "
      + "uploaded file's content — a suggestion only, the author accepts or overrides it")
  @PostMapping(value = "/documents/classify", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasPermission('DOCUMENTS','CREATE')")
  public ClassificationSuggestion classifyUpload(
      @RequestParam(required = false) String title,
      @RequestPart("file") MultipartFile file,
      Principal principal) {
    return classificationService.classifyUpload(title, file, principal.getName());
  }

  @Operation(summary = "Suggest (or re-suggest) a category for an existing document, from its "
      + "latest version — a suggestion only, never applied automatically")
  @PostMapping("/documents/{documentId}/classify")
  @PreAuthorize("hasPermission('DOCUMENTS','UPDATE')")
  public ClassificationSuggestion classifyExisting(
      @PathVariable UUID documentId, Principal principal) {
    return classificationService.classifyExisting(documentId, principal.getName());
  }

  @Operation(summary = "Draft the narrative section of the bureau-de-piste daily report — "
      + "grounded in the real movements/log data; a draft for a human to review before use")
  @PostMapping("/apron/report-draft")
  @PreAuthorize("hasPermission('APRON','READ')")
  public ReportDraftResponse draftApronReport(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      Principal principal) {
    return reportDraftService.draftApronReport(date, principal.getName());
  }

  @Operation(summary = "Narrative analysis of traffic statistics for a period — grounded "
      + "strictly in the aggregated figures, same window as /statistics/overview")
  @PostMapping("/statistics/insight")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public StatsInsightResponse statisticsInsight(
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
      Principal principal) {
    return statsInsightService.insight(from, to, principal.getName());
  }
}
