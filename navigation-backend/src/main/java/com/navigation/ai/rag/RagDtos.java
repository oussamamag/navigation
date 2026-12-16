package com.navigation.ai.rag;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class RagDtos {

  private RagDtos() {}

  public record SourceRef(UUID documentId, String title, Integer version) {}

  public record AskResponse(
      UUID conversationId,
      String answer,
      List<SourceRef> sources,
      String provider,
      String model) {}

  public record SummaryResponse(
      UUID conversationId,
      UUID documentId,
      String documentTitle,
      String summary,
      boolean truncated,
      String provider,
      String model) {}

  /** One of the author's assistant conversations, for the « Mes conversations » list. */
  public record ThreadSummary(UUID threadId, String title, long exchanges, java.time.Instant lastAt) {}

  /** One exchange of a reopened conversation (question, answer, cited sources). */
  public record ThreadExchange(
      UUID conversationId,
      String question,
      String answer,
      boolean synthesis,
      List<SourceRef> sources,
      java.time.Instant createdAt) {}

  /**
   * Informations clés d'un document (SPEC §16.1 « extraction d'informations clés »), extraites
   * par règles : chaque valeur est accompagnée de l'extrait d'où elle vient.
   */
  public record KeyInfoResponse(
      UUID conversationId,
      UUID documentId,
      String documentTitle,
      Integer version,
      List<KeyInfoExtractor.Item> items,
      String method) {}

  /**
   * SPEC §8.8 "aide à la rédaction de rapports" — a draft narrative for the apron (bureau de
   * piste) daily report, grounded in the real movements/log data for that day. A DRAFT: the
   * human reviews/edits it before it goes anywhere near the published report.
   */
  public record ReportDraftResponse(
      UUID conversationId,
      LocalDate date,
      long movements,
      int entryCount,
      String draft,
      String provider,
      String model) {}

  /**
   * SPEC §8.8 "aide à l'analyse statistique" — a narrative read of the traffic statistics for a
   * period, grounded strictly in the aggregated figures passed into the prompt (never computed
   * or guessed by the model itself).
   */
  public record StatsInsightResponse(
      UUID conversationId,
      Instant from,
      Instant to,
      String insight,
      String provider,
      String model) {}

  /**
   * SPEC §8.8 "classification automatique de contenus" — a suggested document category, never
   * silently applied: {@code recognized} is false when the model's suggestion didn't match one
   * of the real active categories, so the frontend must not pre-select anything in that case.
   */
  public record ClassificationSuggestion(
      UUID conversationId,
      String suggestedCategoryCode,
      String suggestedCategoryName,
      String rationale,
      boolean recognized,
      String provider,
      String model) {}
}
