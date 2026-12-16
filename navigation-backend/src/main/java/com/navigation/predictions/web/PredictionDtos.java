package com.navigation.predictions.web;

import com.navigation.predictions.domain.PredictionType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PredictionDtos {

  private PredictionDtos() {}

  /**
   * Mandatory governance banner attached to EVERY forecast response (SPEC §6.2). Its presence is
   * enforced structurally: response records require it in their constructor, so a forecast can never
   * be returned without the advisory / human-validation disclaimer.
   */
  public record AdvisoryNotice(boolean advisory, boolean humanValidationRequired, String notice) {

    public static final String MESSAGE =
        "Aide à la décision — prévision indicative et non contractuelle, produite par heuristique "
            + "statistique sur données historiques. Validation humaine requise ; aucune décision "
            + "opérationnelle ou critique ne doit être prise sur cette seule base (SPEC §6.2).";

    public static AdvisoryNotice standard() {
      return new AdvisoryNotice(true, true, MESSAGE);
    }
  }

  /** One point of a forecast series (a day for traffic, a time-slot/hour for delay risk). */
  public record ForecastPoint(String label, double value, Integer sampleSize) {}

  /** Request for a traffic (movements-per-day) forecast. */
  public record TrafficForecastRequest(
      @Min(1) @Max(30) Integer horizonDays,
      @Min(7) @Max(365) Integer lookbackDays,
      @Size(max = 16) String airlineCode,
      @Size(max = 16) String airportCode) {}

  /** Request for a delay/cancellation-risk forecast. */
  public record DelayRiskForecastRequest(
      @Min(1) @Max(30) Integer horizonDays,
      @Min(7) @Max(365) Integer lookbackDays,
      @Size(max = 16) String airlineCode,
      @Size(max = 16) String airportCode) {}

  /**
   * Traffic forecast result. {@code method} + {@code lookbackDays} give transparency about the
   * heuristic and its input window; {@code confidence} + {@code basis} avoid fabricated precision.
   */
  public record TrafficForecastResponse(
      UUID runId,
      PredictionType type,
      String method,
      int horizonDays,
      int lookbackDays,
      String airlineCode,
      String airportCode,
      String confidence,
      String basis,
      long historicalFlights,
      double averagePerDay,
      List<ForecastPoint> daily,
      AdvisoryNotice advisory) {}

  /** Delay-risk forecast result (overall indicator + per-time-slot breakdown). */
  public record DelayRiskForecastResponse(
      UUID runId,
      PredictionType type,
      String method,
      int horizonDays,
      int lookbackDays,
      String airlineCode,
      String airportCode,
      String confidence,
      String basis,
      long historicalFlights,
      double expectedDelayRatePct,
      double expectedCancellationRatePct,
      double combinedRiskPct,
      String riskLevel,
      List<ForecastPoint> byTimeSlot,
      AdvisoryNotice advisory) {}

  /** A row of the prediction traceability trail (SPEC §6.2 rule 3). */
  public record PredictionRunResponse(
      UUID id,
      Instant requestedAt,
      String requestedBy,
      PredictionType type,
      int horizonDays,
      int lookbackDays,
      String airlineCode,
      String airportCode,
      String method,
      String summary) {}
}
