package com.navigation.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class SecretsGuardTest {

  private static final String REAL_SECRET = "9f2c7a1e5b8d4c3a0e6f1b2d7a9c4e8f";
  private static final String DEV_SECRET = "dev-only-change-me-please-32byte-minimum-secret-value";

  private static SecretsGuard guard(String jwtSecret, String totpKey, boolean seedEnabled) {
    SecretsGuard guard = new SecretsGuard();
    ReflectionTestUtils.setField(guard, "jwtSecret", jwtSecret);
    ReflectionTestUtils.setField(guard, "totpEncryptionKey", totpKey);
    ReflectionTestUtils.setField(guard, "seedEnabled", seedEnabled);
    return guard;
  }

  @Test
  void acceptsStrongSecretsOutsideSeedMode() {
    assertThatCode(() -> guard(REAL_SECRET, REAL_SECRET, false).verify()).doesNotThrowAnyException();
  }

  @Test
  void refusesMissingJwtSecret() {
    assertThatThrownBy(() -> guard("", REAL_SECRET, false).verify())
        .hasMessageContaining("NAVIGATION_JWT_SECRET est absent");
  }

  @Test
  void refusesShortJwtSecret() {
    assertThatThrownBy(() -> guard("trop-court", REAL_SECRET, false).verify())
        .hasMessageContaining("NAVIGATION_JWT_SECRET")
        .hasMessageContaining("trop court");
  }

  @Test
  void refusesDevJwtSecretOutsideSeedMode() {
    assertThatThrownBy(() -> guard(DEV_SECRET, REAL_SECRET, false).verify())
        .hasMessageContaining("NAVIGATION_JWT_SECRET")
        .hasMessageContaining("valeur de développement");
  }

  @Test
  void allowsDevJwtSecretInSeedMode() {
    assertThatCode(() -> guard(DEV_SECRET, DEV_SECRET, true).verify()).doesNotThrowAnyException();
  }

  @Test
  void refusesMissingTotpEncryptionKey() {
    assertThatThrownBy(() -> guard(REAL_SECRET, "", false).verify())
        .hasMessageContaining("NAVIGATION_TOTP_ENCRYPTION_KEY est absent");
  }

  @Test
  void refusesShortTotpEncryptionKey() {
    assertThatThrownBy(() -> guard(REAL_SECRET, "trop-court", false).verify())
        .hasMessageContaining("NAVIGATION_TOTP_ENCRYPTION_KEY")
        .hasMessageContaining("trop court");
  }

  @Test
  void refusesDevTotpEncryptionKeyOutsideSeedMode() {
    assertThatThrownBy(() -> guard(REAL_SECRET, DEV_SECRET, false).verify())
        .hasMessageContaining("NAVIGATION_TOTP_ENCRYPTION_KEY")
        .hasMessageContaining("valeur de développement");
  }
}
