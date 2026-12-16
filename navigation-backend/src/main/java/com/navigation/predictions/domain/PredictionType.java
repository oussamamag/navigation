package com.navigation.predictions.domain;

/**
 * Kind of advisory forecast produced by the prediction engine (SPEC §3.10 / §6.2). Advisory only —
 * never a critical or autonomous decision.
 */
public enum PredictionType {
  /** Expected flight movements per day for an upcoming horizon. */
  TRAFFIC,
  /** Expected delay / cancellation risk for an upcoming period. */
  DELAY_RISK
}
