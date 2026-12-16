package com.navigation.anomalies.domain;

/**
 * Severity of an anomaly candidate. Deliberately NON-CRITICAL only (SPEC §6.2): the detection
 * engine surfaces advisory flags for human review, never a critical/operational alarm. There is no
 * {@code CRITICAL} level here — a genuine operational alarm belongs to the alert center, not the
 * anomaly reviewer.
 */
public enum AnomalySeverity {
  INFO,
  WARNING
}
