package com.navigation.anomalies.web;

import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.domain.AnomalySeverity;
import com.navigation.anomalies.domain.AnomalyType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AnomalyDtos {

  private AnomalyDtos() {}

  /**
   * Mandatory governance banner attached to EVERY anomaly page (SPEC §6.2). Presence is enforced
   * structurally: {@link AnomalyPage} requires it in its constructor, so the anomaly list can never
   * be served without the advisory / human-review disclaimer.
   */
  public record ReviewNotice(boolean advisory, boolean humanReviewRequired, String notice) {

    public static final String MESSAGE =
        "Signalements non critiques — candidats détectés par heuristique explicable et destinés à "
            + "revue humaine. Chaque signalement doit être confirmé ou rejeté par un agent habilité ; "
            + "aucune action opérationnelle ou critique n'est déclenchée automatiquement (SPEC §6.2).";

    public static ReviewNotice standard() {
      return new ReviewNotice(true, true, MESSAGE);
    }
  }

  /** One anomaly candidate with its explanation and review lifecycle. */
  public record AnomalyResponse(
      UUID id,
      AnomalyType type,
      AnomalySeverity severity,
      String title,
      String detail,
      String metric,
      String sourceRef,
      Instant detectedAt,
      AnomalyReviewStatus reviewStatus,
      String reviewedBy,
      Instant reviewedAt,
      String reviewComment) {}

  /**
   * A page of candidates. The {@link ReviewNotice} always travels with the list so the UI cannot
   * present machine flags without the human-review framing.
   */
  public record AnomalyPage(
      List<AnomalyResponse> content, long total, int page, int size, ReviewNotice notice) {}

  /**
   * Review decision payload. A comment is REQUIRED to dismiss (a human must justify discarding a
   * flagged candidate — strengthens traceability) and optional to confirm.
   */
  public record ReviewRequest(@Size(max = 1000) String comment) {}

  /** Dismiss requires a justification comment. */
  public record DismissRequest(@NotBlank @Size(max = 1000) String comment) {}
}
