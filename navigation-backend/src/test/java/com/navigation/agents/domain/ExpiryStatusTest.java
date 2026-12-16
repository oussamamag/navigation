package com.navigation.agents.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ExpiryStatusTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 7, 13);
  private static final int WARN = 30;

  @Test
  void noExpiryDateIsNone() {
    assertThat(ExpiryStatus.of(null, TODAY, WARN)).isEqualTo(ExpiryStatus.NONE);
  }

  @Test
  void pastDateIsExpired() {
    assertThat(ExpiryStatus.of(TODAY.minusDays(1), TODAY, WARN)).isEqualTo(ExpiryStatus.EXPIRED);
  }

  @Test
  void withinWindowIsExpiringSoon() {
    assertThat(ExpiryStatus.of(TODAY.plusDays(10), TODAY, WARN))
        .isEqualTo(ExpiryStatus.EXPIRING_SOON);
    // boundary: exactly at the window edge counts as expiring soon
    assertThat(ExpiryStatus.of(TODAY.plusDays(WARN), TODAY, WARN))
        .isEqualTo(ExpiryStatus.EXPIRING_SOON);
  }

  @Test
  void beyondWindowIsValid() {
    assertThat(ExpiryStatus.of(TODAY.plusDays(WARN + 1), TODAY, WARN)).isEqualTo(ExpiryStatus.VALID);
  }
}
