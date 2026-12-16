package com.navigation.anomalies.domain;

/**
 * Human-review lifecycle of an anomaly candidate (SPEC §6.2 rule 1 + rule 5).
 *
 * <p>Detection only ever produces {@link #NEW}. A human reviewer transitions a candidate to
 * {@link #CONFIRMED} or {@link #DISMISSED}; the engine never resolves its own flags. This enum is
 * the structural guarantee that a machine flag is never auto-actioned.
 */
public enum AnomalyReviewStatus {
  /** Freshly detected candidate awaiting human review. The only status detection can set. */
  NEW,
  /** A human reviewer judged the flag genuine. */
  CONFIRMED,
  /** A human reviewer judged the flag a false positive / not actionable. */
  DISMISSED
}
