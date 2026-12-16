package com.navigation.apron.domain;

/** Kind of apron/ramp log entry (SPEC §8.2). */
public enum ApronLogCategory {
  MOVEMENT,
  COORDINATION,
  OBSERVATION,
  INCIDENT,
  OTHER
}
