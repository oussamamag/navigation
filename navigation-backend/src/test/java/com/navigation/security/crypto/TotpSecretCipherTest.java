package com.navigation.security.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Pure unit test — no Spring context required. */
class TotpSecretCipherTest {

  private final TotpSecretCipher cipher =
      new TotpSecretCipher("unit-test-totp-encryption-key-32bytes-min!");

  @Test
  void roundTripsPlaintext() {
    String ciphertext = cipher.encrypt("JBSWY3DPEHPK3PXP");

    assertThat(ciphertext).isNotEqualTo("JBSWY3DPEHPK3PXP");
    assertThat(cipher.decrypt(ciphertext)).isEqualTo("JBSWY3DPEHPK3PXP");
  }

  @Test
  void producesDifferentCiphertextEachTime() {
    String a = cipher.encrypt("JBSWY3DPEHPK3PXP");
    String b = cipher.encrypt("JBSWY3DPEHPK3PXP");

    assertThat(a).isNotEqualTo(b); // random IV per call
    assertThat(cipher.decrypt(a)).isEqualTo(cipher.decrypt(b));
  }

  @Test
  void cannotBeDecryptedWithADifferentKey() {
    String ciphertext = cipher.encrypt("JBSWY3DPEHPK3PXP");
    TotpSecretCipher other = new TotpSecretCipher("a-totally-different-encryption-key-32bytes!");

    assertThatThrownBy(() -> other.decrypt(ciphertext)).isInstanceOf(IllegalStateException.class);
  }
}
