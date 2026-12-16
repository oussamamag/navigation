package com.navigation.predictions.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import com.navigation.predictions.domain.PredictionRun;
import com.navigation.predictions.domain.PredictionType;
import com.navigation.predictions.repository.PredictionRunRepository;
import com.navigation.predictions.web.PredictionDtos.AdvisoryNotice;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastRequest;
import com.navigation.predictions.web.PredictionDtos.DelayRiskForecastResponse;
import com.navigation.predictions.web.PredictionDtos.ForecastPoint;
import com.navigation.predictions.web.PredictionDtos.PredictionRunResponse;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastRequest;
import com.navigation.predictions.web.PredictionDtos.TrafficForecastResponse;
import jakarta.persistence.criteria.Predicate;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Advisory forecasting engine (SPEC §3.10 Phase 3, governed by §6.2). Forecasts are computed from
 * HISTORICAL flight data with an explainable statistical heuristic — no external LLM produces the
 * numbers. Governance is enforced structurally:
 *
 * <ul>
 *   <li><b>Advisory only</b> — every response carries {@link AdvisoryNotice#standard()} (advisory +
 *       human-validation-required); the response records cannot be built without it.
 *   <li><b>Traceable</b> — every forecast persists a {@link PredictionRun} (method, params, actor,
 *       summary) before returning; that row is the reproducible audit trail (§6.2 rule 3).
 *   <li><b>Transparent</b> — the method label, lookback window, sample size, confidence and basis
 *       note travel with the result so no fabricated precision is implied.
 * </ul>
 *
 * <p>Aggregates in-memory over the lookback window (same approach as {@code StatisticsService}) —
 * adequate for MVP volumes; move to SQL {@code GROUP BY} if the dataset grows large.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PredictionService {

  private static final ZoneOffset ZONE = ZoneOffset.UTC;

  private final FlightRepository flights;
  private final PredictionRunRepository runs;
  private final ObjectMapper objectMapper;

  @Value("${navigation.predictions.default-horizon-days:7}")
  private int defaultHorizon;

  @Value("${navigation.predictions.default-lookback-days:30}")
  private int defaultLookback;

  @Value("${navigation.predictions.risk.moderate-threshold-pct:10}")
  private double moderateThreshold;

  @Value("${navigation.predictions.risk.high-threshold-pct:25}")
  private double highThreshold;

  // --- traffic forecast -----------------------------------------------------

  /**
   * Expected daily flight movements over the next {@code horizonDays}, using the same-weekday
   * historical average over the lookback window (a moving-average heuristic that captures the
   * weekly seasonality of traffic). Days with no historical traffic count as zero so quiet weekdays
   * are not over-forecast.
   */
  @Transactional
  public TrafficForecastResponse forecastTraffic(TrafficForecastRequest req, String actor) {
    int horizon = clampHorizon(req.horizonDays());
    int lookback = clampLookback(req.lookbackDays());
    LocalDate today = LocalDate.now(ZONE);
    LocalDate start = today.minusDays(lookback);

    List<Flight> data = load(start, today, req.airlineCode(), req.airportCode());

    // Count per calendar date, then fold every day of the window (incl. zero days) into weekdays.
    Map<LocalDate, Long> perDate = new HashMap<>();
    for (Flight f : data) {
      LocalDate d = dateOf(f);
      if (d != null) {
        perDate.merge(d, 1L, Long::sum);
      }
    }
    Map<DayOfWeek, long[]> weekday = new EnumMap<>(DayOfWeek.class); // [sum, dayCount]
    List<Long> series = new ArrayList<>();
    for (LocalDate d = start; d.isBefore(today); d = d.plusDays(1)) {
      long c = perDate.getOrDefault(d, 0L);
      series.add(c);
      long[] agg = weekday.computeIfAbsent(d.getDayOfWeek(), k -> new long[2]);
      agg[0] += c;
      agg[1] += 1;
    }

    long total = data.size();
    double overallAvg = lookback == 0 ? 0 : (double) total / lookback;

    List<ForecastPoint> daily = new ArrayList<>();
    for (int i = 1; i <= horizon; i++) {
      LocalDate d = today.plusDays(i);
      long[] agg = weekday.get(d.getDayOfWeek());
      double expected = (agg != null && agg[1] > 0) ? (double) agg[0] / agg[1] : overallAvg;
      Integer sample = agg != null ? (int) agg[1] : 0;
      daily.add(new ForecastPoint(d.toString(), round1(expected), sample));
    }

    double cv = coefficientOfVariation(series, overallAvg);
    String confidence = trafficConfidence(total, series.size(), cv);
    String method =
        "Moyenne historique par jour de semaine (fenêtre glissante de " + lookback + " jours)";
    String basis = total + " vols historiques sur " + lookback + " jours ("
        + String.format("%.0f", overallAvg) + "/jour en moyenne, variabilité "
        + String.format("%.0f%%", cv * 100) + ").";

    Map<String, Object> summary = new java.util.LinkedHashMap<>();
    summary.put("averagePerDay", round1(overallAvg));
    summary.put("historicalFlights", total);
    summary.put("confidence", confidence);
    summary.put("horizonDays", horizon);
    PredictionRun run = persist(PredictionType.TRAFFIC, actor, horizon, lookback,
        req.airlineCode(), req.airportCode(), method, summary);

    return new TrafficForecastResponse(run.getId(), PredictionType.TRAFFIC, method, horizon,
        lookback, req.airlineCode(), req.airportCode(), confidence, basis, total,
        round1(overallAvg), daily, AdvisoryNotice.standard());
  }

  // --- delay-risk forecast --------------------------------------------------

  /**
   * Expected delay / cancellation risk for the upcoming period, derived from the historical
   * delayed+cancelled ratio over the lookback window, plus a per-time-slot (hour of day) breakdown.
   * The risk level is a banded indicator, not a probability of any individual flight being delayed.
   */
  @Transactional
  public DelayRiskForecastResponse forecastDelayRisk(DelayRiskForecastRequest req, String actor) {
    int horizon = clampHorizon(req.horizonDays());
    int lookback = clampLookback(req.lookbackDays());
    LocalDate today = LocalDate.now(ZONE);
    LocalDate start = today.minusDays(lookback);

    List<Flight> data = load(start, today, req.airlineCode(), req.airportCode());
    long total = data.size();
    long delayed = data.stream().filter(f -> f.getStatus() == FlightStatus.DELAYED).count();
    long cancelled = data.stream().filter(f -> f.getStatus() == FlightStatus.CANCELLED).count();

    double delayRate = pct(delayed, total);
    double cancelRate = pct(cancelled, total);
    double combined = pct(delayed + cancelled, total);
    String riskLevel = riskLevel(combined);

    // Per-hour delay+cancel rate as the forecast series.
    long[] hourTotal = new long[24];
    long[] hourFlagged = new long[24];
    for (Flight f : data) {
      Instant ts = f.getScheduledDeparture();
      if (ts == null) {
        continue;
      }
      int h = ts.atZone(ZONE).getHour();
      hourTotal[h]++;
      if (f.getStatus() == FlightStatus.DELAYED || f.getStatus() == FlightStatus.CANCELLED) {
        hourFlagged[h]++;
      }
    }
    List<ForecastPoint> byHour = new ArrayList<>(24);
    for (int h = 0; h < 24; h++) {
      byHour.add(new ForecastPoint(
          String.format("%02d", h), round1(pct(hourFlagged[h], hourTotal[h])), (int) hourTotal[h]));
    }

    String confidence = ratioConfidence(total);
    String method =
        "Taux historique de retard/annulation (fenêtre glissante de " + lookback + " jours)";
    String basis = total + " vols analysés sur les " + lookback + " derniers jours.";

    Map<String, Object> summary = new java.util.LinkedHashMap<>();
    summary.put("expectedDelayRatePct", delayRate);
    summary.put("expectedCancellationRatePct", cancelRate);
    summary.put("combinedRiskPct", combined);
    summary.put("riskLevel", riskLevel);
    summary.put("historicalFlights", total);
    summary.put("confidence", confidence);
    PredictionRun run = persist(PredictionType.DELAY_RISK, actor, horizon, lookback,
        req.airlineCode(), req.airportCode(), method, summary);

    return new DelayRiskForecastResponse(run.getId(), PredictionType.DELAY_RISK, method, horizon,
        lookback, req.airlineCode(), req.airportCode(), confidence, basis, total, delayRate,
        cancelRate, combined, riskLevel, byHour, AdvisoryNotice.standard());
  }

  // --- traceability trail ---------------------------------------------------

  @Transactional(readOnly = true)
  public List<PredictionRunResponse> recentRuns(int limit) {
    return runs.findAllByOrderByCreatedAtDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 200)))
        .stream()
        .map(r -> new PredictionRunResponse(
            r.getId(), r.getCreatedAt(), r.getActor(), r.getType(), r.getHorizonDays(),
            r.getLookbackDays(), r.getAirlineCode(), r.getAirportCode(), r.getMethod(),
            r.getSummary()))
        .toList();
  }

  // --- helpers --------------------------------------------------------------

  private List<Flight> load(LocalDate start, LocalDate endExclusive, String airline, String airport) {
    Instant from = start.atStartOfDay(ZONE).toInstant();
    Instant to = endExclusive.atStartOfDay(ZONE).toInstant();
    return flights.findAll(spec(from, to, airline, airport));
  }

  private static Specification<Flight> spec(Instant from, Instant to, String airline, String airport) {
    return (root, query, cb) -> {
      List<Predicate> p = new ArrayList<>();
      p.add(cb.greaterThanOrEqualTo(root.get("scheduledDeparture"), from));
      p.add(cb.lessThan(root.get("scheduledDeparture"), to));
      if (airline != null && !airline.isBlank()) {
        p.add(cb.equal(cb.upper(root.get("airline").get("code")), airline.trim().toUpperCase()));
      }
      if (airport != null && !airport.isBlank()) {
        String code = airport.trim().toUpperCase();
        p.add(cb.or(
            cb.equal(cb.upper(root.get("origin").get("code")), code),
            cb.equal(cb.upper(root.get("destination").get("code")), code)));
      }
      return cb.and(p.toArray(Predicate[]::new));
    };
  }

  private PredictionRun persist(PredictionType type, String actor, int horizon, int lookback,
      String airline, String airport, String method, Map<String, Object> summary) {
    PredictionRun run = new PredictionRun();
    run.setType(type);
    run.setActor(actor == null || actor.isBlank() ? "system" : actor);
    run.setHorizonDays(horizon);
    run.setLookbackDays(lookback);
    run.setAirlineCode(blankToNull(airline));
    run.setAirportCode(blankToNull(airport));
    run.setMethod(method);
    run.setSummary(toJson(summary));
    return runs.save(run);
  }

  private String toJson(Map<String, Object> summary) {
    try {
      return objectMapper.writeValueAsString(summary);
    } catch (JsonProcessingException e) {
      log.warn("Could not serialize prediction summary: {}", e.getMessage());
      return "{}";
    }
  }

  private int clampHorizon(Integer v) {
    int h = v == null ? defaultHorizon : v;
    return Math.min(Math.max(h, 1), 30);
  }

  private int clampLookback(Integer v) {
    int l = v == null ? defaultLookback : v;
    return Math.min(Math.max(l, 7), 365);
  }

  private String riskLevel(double combinedPct) {
    if (combinedPct >= highThreshold) {
      return "ÉLEVÉ";
    }
    if (combinedPct >= moderateThreshold) {
      return "MODÉRÉ";
    }
    return "FAIBLE";
  }

  private static String trafficConfidence(long total, int days, double cv) {
    if (total < 10 || days < 7) {
      return "FAIBLE (échantillon limité)";
    }
    if (cv <= 0.35) {
      return "ÉLEVÉE";
    }
    return cv <= 0.70 ? "MOYENNE" : "FAIBLE";
  }

  private static String ratioConfidence(long total) {
    if (total < 20) {
      return "FAIBLE (échantillon limité)";
    }
    return total < 100 ? "MOYENNE" : "ÉLEVÉE";
  }

  private static double coefficientOfVariation(List<Long> series, double mean) {
    if (series.isEmpty() || mean <= 0) {
      return 0;
    }
    double variance = series.stream()
        .mapToDouble(v -> (v - mean) * (v - mean))
        .average()
        .orElse(0);
    return Math.sqrt(variance) / mean;
  }

  private static LocalDate dateOf(Flight f) {
    Instant ts = f.getScheduledDeparture();
    return ts == null ? null : ts.atZone(ZONE).toLocalDate();
  }

  private static double pct(long part, long total) {
    return total == 0 ? 0.0 : Math.round(part * 1000.0 / total) / 10.0;
  }

  private static double round1(double v) {
    return Math.round(v * 10.0) / 10.0;
  }

  private static String blankToNull(String s) {
    return (s == null || s.isBlank()) ? null : s.trim();
  }
}
