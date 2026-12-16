package com.navigation.apron.domain;

/**
 * Lifecycle of an apron log entry's coordination hand-off to another service (cahier des charges
 * §8.2). {@code null} on the owning {@link ApronLog} means "never routed". Once routed:
 *
 * <pre>
 *   ROUTED --acknowledge--&gt; ACKNOWLEDGED --resolve--&gt; RESOLVED
 *   ROUTED --reject-------&gt; REJECTED
 *   ACKNOWLEDGED --reject--&gt; REJECTED
 * </pre>
 *
 * {@link #RESOLVED} and {@link #REJECTED} are terminal — see {@code ApronCoordinationService} for
 * the exact transition table. A log entry can be re-routed once it reaches a terminal state.
 */
public enum CoordinationStatus {
  ROUTED,
  ACKNOWLEDGED,
  RESOLVED,
  REJECTED
}
