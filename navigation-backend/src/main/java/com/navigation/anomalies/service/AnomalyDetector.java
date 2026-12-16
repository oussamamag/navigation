package com.navigation.anomalies.service;

import com.navigation.admin.domain.AnomalyDetectionSettings;
import com.navigation.admin.repository.AnomalyDetectionSettingsRepository;
import com.navigation.anomalies.domain.Anomaly;
import com.navigation.anomalies.domain.AnomalySeverity;
import com.navigation.anomalies.domain.AnomalyType;
import com.navigation.anomalies.repository.AnomalyRepository;
import com.navigation.flights.domain.Flight;
import com.navigation.flights.domain.FlightStatus;
import com.navigation.flights.repository.FlightRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.Duration;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Non-critical anomaly detection engine (SPEC §3.10 Phase 3, governed by §6.2).
 *
 * <p>Scans operational flight data with EXPLAINABLE heuristics (no black-box ML) and materializes
 * anomaly CANDIDATES for human review. Mirrors the alert scanner's idempotent design: each flag
 * carries a natural {@code dedupeKey}, so a re-scan never duplicates an open candidate. Runs on a
 * schedule and on demand ({@code POST /anomalies/refresh}).
 *
 * <p><b>Governance (§6.2):</b> every candidate is born {@code NEW} and states WHY it fired (a
 * human-readable detail + the metric/threshold that tripped). The detector NEVER confirms,
 * dismisses or otherwise resolves a flag — that is exclusively a human action in
 * {@code AnomalyService}. Nothing here takes an operational decision.
 *
 * <p>Aggregates in-memory over the lookback window (same approach as {@code StatisticsService} /
 * {@code PredictionService}) — adequate for MVP volumes; move to SQL if the dataset grows large.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnomalyDetector {

  private static final ZoneOffset ZONE = ZoneOffset.UTC;

  private final AnomalyRepository anomalies;
  private final FlightRepository flights;
  private final AnomalyDetectionSettingsRepository anomalySettings;

  // YAML fallback defaults (Admin module, SPEC §3.11/§9.3 "gestion des seuils statistiques"):
  // used only if the admin-configurable anomaly_detection_settings row is ever missing. In normal
  // operation the DB row (seeded by Liquibase 0025-anomaly-detection-settings, editable via
  // PUT /api/v1/admin/settings/anomaly-detection) wins — re-read on every scan, see generateAll().

  /** Historical window (days) used to build baselines for the statistical detectors. */
  @Value("${navigation.anomalies.lookback-days:30}")
  private int defaultLookbackDays;

  /** Number of standard deviations beyond the mean that marks a statistical outlier. */
  @Value("${navigation.anomalies.outlier-sigma:3.0}")
  private double defaultOutlierSigma;

  /** Absolute floor (minutes) below which a delay is never flagged, regardless of sigma — avoids
   * noise on small/low-variance datasets. */
  @Value("${navigation.anomalies.min-delay-minutes:60}")
  private int defaultMinDelayMinutes;

  @Scheduled(fixedDelayString = "${navigation.anomalies.scan-interval-ms:600000}", initialDelay = 30000)
  @Transactional
  public int generateAll() {
    AnomalyDetectionSettings settings = anomalySettings.findFirstByOrderByCreatedAtAsc().orElse(null);
    int lookbackDays = settings == null ? defaultLookbackDays : settings.getLookbackDays();
    double outlierSigma = settings == null ? defaultOutlierSigma : settings.getOutlierSigma();
    int minDelayMinutes = settings == null ? defaultMinDelayMinutes : settings.getMinDelayMinutes();

    LocalDate today = LocalDate.now(ZONE);
    Instant from = today.minusDays(lookbackDays).atStartOfDay(ZONE).toInstant();
    List<Flight> window = flights.findAll(scheduledOnOrAfter(from));

    int created =
        scanDelayOutliers(window, outlierSigma, minDelayMinutes)
            + scanTimeOrder(window)
            + scanStatusMismatch(window)
            + scanMissingCompletionData(window)
            + scanVolumeSpikes(window, today, outlierSigma);
    if (created > 0) {
      log.info("Anomaly scan flagged {} new candidate(s) for human review", created);
    }
    return created;
  }

  // --- statistical outlier: departure delay --------------------------------

  /**
   * Flags flights whose actual departure delay exceeds a <b>robust</b> threshold AND is at least
   * {@code minDelayMinutes}.
   *
   * <p>Delays are strongly skewed (many small ones, a few very large ones): with
   * {@code mean + k·stddev} the large delays inflate the mean and the standard deviation and hide
   * one another ("masking"). The threshold therefore uses the median and the MAD (median absolute
   * deviation), scaled by 1.4826 so that it estimates a standard deviation for normal data:
   * {@code median + k · 1.4826 · MAD}, with {@code k} = the admin-set {@code outlierSigma}.
   * When more than half of the delays are identical the MAD is 0 and carries no information: the
   * classical {@code mean + k·stddev} is used instead. The metric always states which one applied.
   */
  private int scanDelayOutliers(List<Flight> window, double outlierSigma, int minDelayMinutes) {
    List<Long> minutes = new ArrayList<>();
    for (Flight f : window) {
      Long d = departureDelayMinutes(f);
      if (d != null && d > 0) {
        minutes.add(d);
      }
    }
    if (minutes.size() < 5) {
      return 0; // too little history to define an outlier responsibly
    }
    double median = median(minutes.stream().mapToDouble(Long::doubleValue).toArray());
    double mad = median(minutes.stream().mapToDouble(v -> Math.abs(v - median)).toArray());
    double threshold;
    String basis;
    if (mad > 0) {
      double robustSigma = MAD_TO_SIGMA * mad;
      threshold = Math.max(median + outlierSigma * robustSigma, minDelayMinutes);
      basis = String.format("médiane %.0f min + %.1f×1,4826×MAD %.1f min", median, outlierSigma, mad);
    } else {
      double mean = minutes.stream().mapToLong(Long::longValue).average().orElse(0);
      double variance = minutes.stream()
          .mapToDouble(v -> (v - mean) * (v - mean))
          .average()
          .orElse(0);
      double stddev = Math.sqrt(variance);
      threshold = Math.max(mean + outlierSigma * stddev, minDelayMinutes);
      basis = String.format("moyenne %.0f min + %.1fσ×%.0f min, MAD nulle", mean, outlierSigma, stddev);
    }

    int n = 0;
    for (Flight f : window) {
      Long d = departureDelayMinutes(f);
      if (d == null || d <= threshold) {
        continue;
      }
      String key = "DELAY_OUTLIER:" + f.getId();
      String metric = String.format("Retard %d min > seuil %.0f min (%s, plancher %d min, n=%d)",
          d, threshold, basis, minDelayMinutes, minutes.size());
      n += createIfNew(key, AnomalyType.OUTLIER_DELAY, AnomalySeverity.WARNING,
          "Retard atypique au départ",
          f.getFlightNumber() + " · retard de " + d + " min, très au-delà de la normale historique.",
          metric, f.getFlightNumber());
    }
    return n;
  }

  // --- data consistency: arrival before departure --------------------------

  private int scanTimeOrder(List<Flight> window) {
    int n = 0;
    for (Flight f : window) {
      Instant dep = f.getActualDeparture();
      Instant arr = f.getActualArrival();
      if (dep != null && arr != null && arr.isBefore(dep)) {
        String key = "TIME_ORDER:" + f.getId();
        String metric = "Arrivée réelle " + arr + " antérieure au départ réel " + dep + ".";
        n += createIfNew(key, AnomalyType.ARRIVAL_BEFORE_DEPARTURE, AnomalySeverity.WARNING,
            "Incohérence temporelle",
            f.getFlightNumber() + " · l'heure d'arrivée réelle précède l'heure de départ réelle.",
            metric, f.getFlightNumber());
      }
    }
    return n;
  }

  // --- data consistency: actual time set but status not updated ------------

  private int scanStatusMismatch(List<Flight> window) {
    int n = 0;
    for (Flight f : window) {
      FlightStatus s = f.getStatus();
      // An arrival was recorded but the flight is not in a completed/diverted state.
      if (f.getActualArrival() != null
          && s != FlightStatus.LANDED
          && s != FlightStatus.DIVERTED) {
        String key = "STATUS_MISMATCH:ARR:" + f.getId();
        String metric = "actual_arrival renseigné mais statut = " + s
            + " (attendu LANDED ou DIVERTED).";
        n += createIfNew(key, AnomalyType.ACTUAL_TIME_STATUS_MISMATCH, AnomalySeverity.INFO,
            "Statut non mis à jour",
            f.getFlightNumber() + " · heure d'arrivée réelle renseignée alors que le statut est "
                + s + ".",
            metric, f.getFlightNumber());
      }
      // A departure was recorded but the flight is still shown as not yet departed.
      if (f.getActualDeparture() != null
          && (s == FlightStatus.SCHEDULED || s == FlightStatus.BOARDING)) {
        String key = "STATUS_MISMATCH:DEP:" + f.getId();
        String metric = "actual_departure renseigné mais statut = " + s
            + " (vol présenté comme non parti).";
        n += createIfNew(key, AnomalyType.ACTUAL_TIME_STATUS_MISMATCH, AnomalySeverity.INFO,
            "Statut non mis à jour",
            f.getFlightNumber() + " · heure de départ réelle renseignée alors que le statut est "
                + s + ".",
            metric, f.getFlightNumber());
      }
    }
    return n;
  }

  // --- data completeness: completed flight missing mandatory times ---------

  private int scanMissingCompletionData(List<Flight> window) {
    int n = 0;
    for (Flight f : window) {
      if (f.getStatus() != FlightStatus.LANDED) {
        continue;
      }
      List<String> missing = new ArrayList<>();
      if (f.getActualDeparture() == null) {
        missing.add("départ réel");
      }
      if (f.getActualArrival() == null) {
        missing.add("arrivée réelle");
      }
      if (missing.isEmpty()) {
        continue;
      }
      String key = "MISSING_DATA:" + f.getId();
      String metric = "Statut = LANDED mais champ(s) manquant(s) : " + String.join(", ", missing)
          + ".";
      n += createIfNew(key, AnomalyType.MISSING_COMPLETION_DATA, AnomalySeverity.WARNING,
          "Données de vol incomplètes",
          f.getFlightNumber() + " · vol arrivé sans " + String.join(" ni ", missing) + ".",
          metric, f.getFlightNumber());
    }
    return n;
  }

  // --- unusual movement volume vs same-weekday baseline --------------------

  /**
   * Counts movements per calendar day in the window, then for each day compares its count to the
   * mean+stddev of the OTHER days sharing the same weekday. A day whose count exceeds
   * {@code mean + outlierSigma * stddev} (and there are at least 3 same-weekday samples) is flagged
   * as an unusual-volume candidate. Skips the current (partial) day.
   */
  private int scanVolumeSpikes(List<Flight> window, LocalDate today, double outlierSigma) {
    Map<LocalDate, Long> perDate = new HashMap<>();
    for (Flight f : window) {
      LocalDate d = dateOf(f);
      if (d != null && d.isBefore(today)) {
        perDate.merge(d, 1L, Long::sum);
      }
    }
    // Group day-counts by weekday.
    Map<java.time.DayOfWeek, List<Long>> byWeekday = new EnumMap<>(java.time.DayOfWeek.class);
    for (Map.Entry<LocalDate, Long> e : perDate.entrySet()) {
      byWeekday.computeIfAbsent(e.getKey().getDayOfWeek(), k -> new ArrayList<>()).add(e.getValue());
    }

    int n = 0;
    for (Map.Entry<LocalDate, Long> e : perDate.entrySet()) {
      LocalDate day = e.getKey();
      long count = e.getValue();
      List<Long> peers = byWeekday.get(day.getDayOfWeek());
      if (peers == null || peers.size() < 4) {
        continue; // need enough same-weekday history (this day + >=3 others)
      }
      // Baseline from the OTHER same-weekday days (exclude the day under test).
      List<Long> others = new ArrayList<>(peers);
      others.remove(Long.valueOf(count)); // removes one occurrence of this day's value
      double mean = others.stream().mapToLong(Long::longValue).average().orElse(0);
      double variance = others.stream()
          .mapToDouble(v -> (v - mean) * (v - mean))
          .average()
          .orElse(0);
      double stddev = Math.sqrt(variance);
      double threshold = mean + outlierSigma * stddev;
      if (stddev <= 0 || count <= threshold) {
        continue;
      }
      String key = "VOLUME_SPIKE:" + day;
      String metric = String.format(
          "%d mouvements le %s (%s) > seuil %.0f (moyenne %s %.1f + %.1fσ×%.1f, n=%d)",
          count, day, day.getDayOfWeek(), threshold, day.getDayOfWeek(), mean, outlierSigma,
          stddev, others.size());
      n += createIfNew(key, AnomalyType.VOLUME_SPIKE, AnomalySeverity.INFO,
          "Volume de trafic inhabituel",
          count + " mouvements le " + day + ", nettement au-dessus de la normale pour un "
              + weekdayFr(day.getDayOfWeek()) + ".",
          metric, day.toString());
    }
    return n;
  }

  // --- helpers -------------------------------------------------------------

  /** Scale factor making the MAD a consistent estimator of the standard deviation (normal data). */
  static final double MAD_TO_SIGMA = 1.4826;

  /** Median of the values (the array is sorted in place). */
  static double median(double[] values) {
    java.util.Arrays.sort(values);
    int n = values.length;
    return n % 2 == 1 ? values[n / 2] : (values[n / 2 - 1] + values[n / 2]) / 2.0;
  }


  private int createIfNew(String dedupeKey, AnomalyType type, AnomalySeverity severity,
      String title, String detail, String metric, String sourceRef) {
    if (anomalies.existsByDedupeKey(dedupeKey)) {
      return 0;
    }
    Anomaly a = new Anomaly();
    a.setDedupeKey(dedupeKey);
    a.setType(type);
    a.setSeverity(severity);
    a.setTitle(title);
    a.setDetail(detail);
    a.setMetric(metric);
    a.setSourceRef(sourceRef);
    a.setDetectedAt(Instant.now());
    // reviewStatus stays NEW: detection never resolves its own flags (SPEC §6.2 rule 1).
    anomalies.save(a);
    return 1;
  }

  private static Long departureDelayMinutes(Flight f) {
    Instant sched = f.getScheduledDeparture();
    Instant actual = f.getActualDeparture();
    if (sched == null || actual == null) {
      return null;
    }
    return Duration.between(sched, actual).toMinutes();
  }

  private static Specification<Flight> scheduledOnOrAfter(Instant from) {
    return (root, query, cb) -> {
      List<Predicate> p = new ArrayList<>();
      p.add(cb.or(
          cb.greaterThanOrEqualTo(root.get("scheduledDeparture"), from),
          cb.isNull(root.get("scheduledDeparture"))));
      return cb.and(p.toArray(Predicate[]::new));
    };
  }

  private static LocalDate dateOf(Flight f) {
    Instant ts = f.getScheduledDeparture();
    return ts == null ? null : ts.atZone(ZONE).toLocalDate();
  }

  private static String weekdayFr(java.time.DayOfWeek d) {
    return switch (d) {
      case MONDAY -> "lundi";
      case TUESDAY -> "mardi";
      case WEDNESDAY -> "mercredi";
      case THURSDAY -> "jeudi";
      case FRIDAY -> "vendredi";
      case SATURDAY -> "samedi";
      case SUNDAY -> "dimanche";
    };
  }
}
