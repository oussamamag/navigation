package com.navigation.security.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Pure unit test — no Spring context required. Mirrors {@link TotpSecretCipherTest}. */
class WebhookSecretCipherTest {

  private final WebhookSecretCipher cipher =
      new WebhookSecretCipher("unit-test-webhook-encryption-key-32bytes-min!");

  @Test
  void roundTripsPlaintext() {
    String ciphertext = cipher.encrypt("a-long-enough-webhook-secret");

    assertThat(ciphertext).isNotEqualTo("a-long-enough-webhook-secret");
    assertThat(cipher.decrypt(ciphertext)).isEqualTo("a-long-enough-webhook-secret");
  }

  @Test
  void producesDifferentCiphertextEachTime() {
    String a = cipher.encrypt("a-long-enough-webhook-secret");
    String b = cipher.encrypt("a-long-enough-webhook-secret");

    assertThat(a).isNotEqualTo(b); // random IV per call
    assertThat(cipher.decrypt(a)).isEqualTo(cipher.decrypt(b));
  }

  @Test
  void cannotBeDecryptedWithADifferentKey() {
    String ciphertext = cipher.encrypt("a-long-enough-webhook-secret");
    WebhookSecretCipher other = new WebhookSecretCipher("a-totally-different-encryption-key-32b!");

    assertThatThrownBy(() -> other.decrypt(ciphertext)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void isConfiguredReflectsWhetherAKeyWasSupplied() {
    assertThat(cipher.isConfigured()).isTrue();
    assertThat(new WebhookSecretCipher("").isConfigured()).isFalse();
    assertThat(new WebhookSecretCipher(null).isConfigured()).isFalse();
  }

  @Test
  void encryptingWithoutAConfiguredKeyFailsFastInsteadOfUsingAWeakImplicitKey() {
    WebhookSecretCipher unconfigured = new WebhookSecretCipher("");

    assertThatThrownBy(() -> unconfigured.encrypt("a-long-enough-webhook-secret"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("NAVIGATION_WEBHOOK_ENCRYPTION_KEY");
  }
}
