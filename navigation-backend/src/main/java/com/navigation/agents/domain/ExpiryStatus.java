package com.navigation.agents.domain;

import java.time.LocalDate;

/** Lifecycle state of a certification derived from its expiry date. */
public enum ExpiryStatus {
  /** No expiry date recorded. */
  NONE,
  /** Expiry is comfortably in the future. */
  VALID,
  /** Expiry falls within the warning window. */
  EXPIRING_SOON,
  /** Expiry date has passed. */
  EXPIRED;

  public static ExpiryStatus of(LocalDate expiry, LocalDate today, int warningDays) {
    if (expiry == null) {
      return NONE;
    }
    if (expiry.isBefore(today)) {
      return EXPIRED;
    }
    if (!expiry.isAfter(today.plusDays(warningDays))) {
      return EXPIRING_SOON;
    }
    return VALID;
  }
}
