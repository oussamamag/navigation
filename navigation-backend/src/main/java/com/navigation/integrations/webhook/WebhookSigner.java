package com.navigation.integrations.webhook;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signs an outbound webhook payload with HMAC-SHA256, hex-encoded and prefixed exactly like
 * GitHub's {@code X-Hub-Signature-256} header (the same scheme this repo's own Tekton event
 * listener already validates, see {@code infra/tekton/event-listener.yaml}) — reused here for
 * consistency rather than inventing a second signing convention. The receiving third-party system
 * recomputes this HMAC over the raw request body with the shared secret and rejects the delivery
 * if it does not match, so Navigation never has to trust an unauthenticated inbound confirmation.
 */
public final class WebhookSigner {

  private static final String ALGORITHM = "HmacSHA256";

  private WebhookSigner() {}

  /** Returns {@code "sha256=<hex>"} for {@code payload}, keyed with the admin-configured secret. */
  public static String sign(byte[] payload, String secret) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
      byte[] digest = mac.doFinal(payload);
      return "sha256=" + toHex(digest);
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException("Failed to sign webhook payload", e);
    }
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
