package com.navigation.predictions.web;

import com.navigation.predictions.service.PredictionService;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastRequest;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastResponse;
import com.navigation.predictions.web.PredictionDtos.PredictionRunResponse;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastRequest;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI predictions — advisory traffic &amp; delay forecasting (SPEC §3.10 Phase 3, governed by §6.2).
 *
 * <p><b>Advisory only.</b> Every response carries an explicit advisory / human-validation-required
 * disclaimer and the method + input window used; the platform never takes an autonomous or critical
 * decision on these figures.
 *
 * <p><b>RBAC.</b> Predictions are a quantitative extension of the Statistics module (traffic &amp;
 * delay analytics over flight data), so read access is gated on {@code STATISTICS:READ} — the
 * Statistics row is {@code R} for every role in SPEC §8, and the AI Assistant row is likewise
 * {@code R} for all, so this gate is at least as strict. Each forecast also persists a
 * {@code PredictionRun} traceability row and is auto-audited (POST) by the audit interceptor.
 */
@Tag(name = "Predictions")
@RestController
@RequestMapping("/api/v1/predictions")
@RequiredArgsConstructor
public class PredictionController {

  private final PredictionService predictionService;

  @Operation(summary = "Advisory traffic forecast (expected daily movements) — non-binding")
  @PostMapping("/traffic")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public TrafficForecastResponse traffic(
      @Valid @RequestBody TrafficForecastRequest request, Principal principal) {
    return predictionService.forecastTraffic(request, principal.getName());
  }

  @Operation(summary = "Advisory delay/cancellation-risk forecast — non-binding")
  @PostMapping("/delay-risk")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public DelayRiskForecastResponse delayRisk(
      @Valid @RequestBody DelayRiskForecastRequest request, Principal principal) {
    return predictionService.forecastDelayRisk(request, principal.getName());
  }

  @Operation(summary = "Recent prediction runs — the advisory-forecast traceability trail")
  @GetMapping("/runs")
  @PreAuthorize("hasPermission('STATISTICS','READ')")
  public List<PredictionRunResponse> runs(@RequestParam(defaultValue = "20") int limit) {
    return predictionService.recentRuns(limit);
  }
}
