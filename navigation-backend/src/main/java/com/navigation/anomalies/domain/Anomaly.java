package com.navigation.anomalies.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A NON-CRITICAL anomaly candidate flagged by the detection engine (SPEC §3.10 Phase 3, governed by
 * §6.2). Generated from operational data with explainable heuristics, deduplicated by
 * {@code dedupeKey} so re-scans do not duplicate open flags.
 *
 * <p><b>Human-in-the-loop is structural.</b> A candidate is born {@link AnomalyReviewStatus#NEW};
 * only a human review transitions it to {@code CONFIRMED} / {@code DISMISSED}, recording who,
 * when and why. The detector never sets a review status — it cannot resolve its own flags (§6.2
 * rule 1). Every flag also states WHY it fired via {@link #detail} + {@link #metric}.
 */
@Entity
@Table(name = "anomalies")
@Getter
@Setter
public class Anomaly extends AuditableEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = 32)
  private AnomalyType type;

  @Enumerated(EnumType.STRING)
  @Column(name = "severity", nullable = false, length = 16)
  private AnomalySeverity severity;

  @Column(name = "title", nullable = false, length = 160)
  private String title;

  /** Human-readable explanation of WHAT was observed. */
  @Column(name = "detail", nullable = false, length = 1000)
  private String detail;

  /** The metric + threshold that made the heuristic fire (transparency, SPEC §6.2). */
  @Column(name = "metric", length = 400)
  private String metric;

  /** Human-readable source reference (flight number, date…). */
  @Column(name = "source_ref", length = 64)
  private String sourceRef;

  /** Natural key used to avoid re-creating the same candidate on each scan. */
  @Column(name = "dedupe_key", nullable = false, unique = true, length = 160)
  private String dedupeKey;

  @Column(name = "detected_at", nullable = false)
  private Instant detectedAt = Instant.now();

  // --- human-review lifecycle (never set by detection) ----------------------

  @Enumerated(EnumType.STRING)
  @Column(name = "review_status", nullable = false, length = 16)
  private AnomalyReviewStatus reviewStatus = AnomalyReviewStatus.NEW;

  @Column(name = "reviewed_by", length = 64)
  private String reviewedBy;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "review_comment", length = 1000)
  private String reviewComment;
}
