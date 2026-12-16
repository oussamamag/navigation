package com.navigation.integrations.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

/**
 * Pure unit test — no Spring context required. Confirms the signature is a correct HMAC-SHA256
 * (computed independently with the JDK's own {@link Mac}, not by re-reading {@link WebhookSigner}'s
 * own logic back at itself) and that any change to the payload or the secret is detectable, which
 * is the entire point of signing a webhook delivery (cahier des charges §9.5).
 */
class WebhookSignerTest {

  private static final String SECRET = "a-long-enough-webhook-secret";

  @Test
  void matchesAnIndependentlyComputedHmacSha256() throws NoSuchAlgorithmException, InvalidKeyException {
    byte[] payload = "{\"event\":\"ALERT_CRITICAL\"}".getBytes(StandardCharsets.UTF_8);

    String signature = WebhookSigner.sign(payload, SECRET);

    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    byte[] expected = mac.doFinal(payload);
    assertThat(signature).isEqualTo("sha256=" + toHex(expected));
  }

  @Test
  void hasTheGitHubStyleSha256Prefix() {
    String signature = WebhookSigner.sign("payload".getBytes(StandardCharsets.UTF_8), SECRET);

    assertThat(signature).startsWith("sha256=");
    assertThat(signature).hasSize("sha256=".length() + 64); // 32-byte digest, hex-encoded
  }

  @Test
  void tamperingWithThePayloadChangesTheSignature() {
    byte[] original = "{\"severity\":\"CRITICAL\"}".getBytes(StandardCharsets.UTF_8);
    byte[] tampered = "{\"severity\":\"INFO\"}".getBytes(StandardCharsets.UTF_8);

    String originalSignature = WebhookSigner.sign(original, SECRET);
    String tamperedSignature = WebhookSigner.sign(tampered, SECRET);

    assertThat(originalSignature).isNotEqualTo(tamperedSignature);
  }

  @Test
  void aDifferentSecretAlsoChangesTheSignature() {
    byte[] payload = "{\"severity\":\"CRITICAL\"}".getBytes(StandardCharsets.UTF_8);

    String a = WebhookSigner.sign(payload, SECRET);
    String b = WebhookSigner.sign(payload, "a-totally-different-webhook-secret");

    assertThat(a).isNotEqualTo(b);
  }

  @Test
  void signingIsDeterministicForTheSamePayloadAndSecret() {
    byte[] payload = "{\"severity\":\"CRITICAL\"}".getBytes(StandardCharsets.UTF_8);

    assertThat(WebhookSigner.sign(payload, SECRET)).isEqualTo(WebhookSigner.sign(payload, SECRET));
  }

  private static String toHex(byte[] bytes) {
    StringBuilder sb = new StringBuilder(bytes.length * 2);
    for (byte b : bytes) {
      sb.append(Character.forDigit((b >> 4) & 0xF, 16));
      sb.append(Character.forDigit(b & 0xF, 16));
    }
    return sb.toString();
  }
}
