package com.navigation.anomalies.domain;

/**
 * Kind of non-critical anomaly candidate flagged by the detection engine (SPEC §3.10 Phase 3).
 * Each value maps to one explainable heuristic in {@code AnomalyDetector}; none represents an
 * operational instruction — every flag is advisory and awaits human review (SPEC §6.2).
 */
public enum AnomalyType {
  /** Departure delay far beyond the historical mean (statistical outlier). */
  OUTLIER_DELAY,
  /** Data consistency: a recorded arrival time precedes the recorded departure time. */
  ARRIVAL_BEFORE_DEPARTURE,
  /** Data consistency: actual times recorded but the status was not moved to a matching state. */
  ACTUAL_TIME_STATUS_MISMATCH,
  /** Data completeness: a completed (landed) flight is missing mandatory actual times. */
  MISSING_COMPLETION_DATA,
  /** Unusual daily movement volume versus the historical same-weekday baseline. */
  VOLUME_SPIKE
}
