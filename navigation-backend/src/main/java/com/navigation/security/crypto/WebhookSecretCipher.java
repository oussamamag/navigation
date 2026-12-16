package com.navigation.security.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Encrypts/decrypts the admin-configured webhook secret at rest ({@code
 * webhook_settings.secret_encrypted}) with AES-256-GCM — same scheme as {@link TotpSecretCipher},
 * reused rather than re-derived because this project treats "a secret that must be stored and
 * later read back" as a single, previously-solved problem (no second hand-rolled crypto path).
 *
 * <p>Unlike the TOTP key, this one is <b>not</b> enforced by {@code SecretsGuard} at startup: the
 * webhook is an opt-in admin feature that starts disabled (SPEC §9.5), so a deployment that never
 * configures it should not be forced to provision an extra secret. The key is only required the
 * moment an admin actually sets a webhook secret — at that point {@link #encrypt} fails fast with
 * a clear message instead of silently deriving a key from an empty string. Same convention as
 * LDAP's manager password: optional infrastructure, validated only when the feature is actually
 * used.
 */
@Component
public class WebhookSecretCipher {

  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int GCM_TAG_BITS = 128;
  private static final int IV_BYTES = 12;

  private final String rawKey;

  public WebhookSecretCipher(
      @Value("${navigation.security.webhook.encryption-key:}") String encryptionKey) {
    this.rawKey = encryptionKey;
  }

  public boolean isConfigured() {
    return StringUtils.hasText(rawKey);
  }

  /** Returns Base64(iv || ciphertext+tag). A fresh random IV is generated on every call. */
  public String encrypt(String plaintext) {
    try {
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      byte[] iv = new byte[IV_BYTES];
      new SecureRandom().nextBytes(iv);
      cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, iv));
      byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      ByteBuffer combined = ByteBuffer.allocate(iv.length + ciphertext.length);
      combined.put(iv).put(ciphertext);
      return Base64.getEncoder().encodeToString(combined.array());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Failed to encrypt webhook secret", e);
    }
  }

  public String decrypt(String stored) {
    try {
      byte[] combined = Base64.getDecoder().decode(stored);
      byte[] iv = Arrays.copyOfRange(combined, 0, IV_BYTES);
      byte[] ciphertext = Arrays.copyOfRange(combined, IV_BYTES, combined.length);
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(GCM_TAG_BITS, iv));
      return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Failed to decrypt webhook secret", e);
    }
  }

  private SecretKeySpec key() {
    if (!isConfigured()) {
      throw new IllegalStateException(
          "NAVIGATION_WEBHOOK_ENCRYPTION_KEY is not configured on this server");
    }
    return new SecretKeySpec(sha256(rawKey), "AES");
  }

  private static byte[] sha256(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }
}
