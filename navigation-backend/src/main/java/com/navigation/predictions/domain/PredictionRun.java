package com.navigation.predictions.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Traceability record for one advisory forecast (SPEC §6.2 rule 3: results must stay traceable).
 * Persisting a run IS the prediction audit trail: who requested what forecast, with which
 * parameters and method, and the result summary. Forecasts are advisory only — this row exists so
 * every prediction shown to a user can be reproduced and reviewed by a human.
 */
@Entity
@Table(name = "prediction_runs")
@Getter
@Setter
public class PredictionRun extends AuditableEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = 16)
  private PredictionType type;

  /** Requesting user (redundant with createdBy but explicit for the traceability query). */
  @Column(name = "actor", nullable = false, length = 64)
  private String actor;

  @Column(name = "horizon_days", nullable = false)
  private int horizonDays;

  @Column(name = "lookback_days", nullable = false)
  private int lookbackDays;

  @Column(name = "airline_code", length = 16)
  private String airlineCode;

  @Column(name = "airport_code", length = 16)
  private String airportCode;

  /** Human-readable label of the heuristic used (transparency, SPEC §6.2). */
  @Column(name = "method", nullable = false, length = 200)
  private String method;

  /** Headline result JSON summary (the forecast values + confidence/basis). */
  @Column(name = "summary", columnDefinition = "text")
  private String summary;
}
