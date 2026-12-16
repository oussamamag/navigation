package com.navigation.apron.domain;

/** A transition applied to an apron log entry's {@link CoordinationStatus} (cahier des charges §8.2). */
public enum CoordinationAction {
  /** The routed-to service acknowledges receipt → ACKNOWLEDGED. */
  ACKNOWLEDGE,
  /** The routed-to service marks the coordination handled → RESOLVED. */
  RESOLVE,
  /** The routed-to service sends it back unhandled, with a reason → REJECTED. */
  REJECT
}
