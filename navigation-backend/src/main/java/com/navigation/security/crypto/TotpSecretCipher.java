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

/**
 * Encrypts/decrypts TOTP secrets at rest ({@code users.mfa_secret_encrypted}) with AES-256-GCM.
 *
 * <p>There was no existing field-level-encryption convention in this codebase to reuse: secrets
 * so far were either one-way hashed (BCrypt passwords — not reversible, unusable for a value we
 * must later read back to verify a 6-digit code) or kept out of the database entirely as env vars
 * validated by {@link com.navigation.security.SecretsGuard} (the JWT signing key). A TOTP secret
 * is neither — it must be stored, must be recoverable, and must not sit in the database in clear.
 * This class is the smallest standard building block for that: a single AES-256 key, loaded the
 * same way the JWT secret is (env var, validated at startup by {@code SecretsGuard}, never a
 * usable default outside demo mode), used only with the JDK's own AES/GCM implementation — no
 * hand-rolled cryptography. The TOTP algorithm itself (RFC 6238) is handled entirely by the
 * {@code dev.samstevens.totp} library, not by this class.
 *
 * <p>The configured secret is hashed with SHA-256 to obtain exactly 32 bytes (AES-256 requires a
 * fixed key length, unlike HMAC), so any sufficiently long operator-supplied string works, mirroring
 * the JWT secret's own "any string ≥32 bytes" contract. A dedicated KMS/HSM-backed envelope key
 * would be stronger still — flagged as a follow-up, not implemented here (no such infrastructure
 * exists yet in this project).
 */
@Component
public class TotpSecretCipher {

  private static final String TRANSFORMATION = "AES/GCM/NoPadding";
  private static final int GCM_TAG_BITS = 128;
  private static final int IV_BYTES = 12;

  private final SecretKeySpec key;

  public TotpSecretCipher(@Value("${navigation.security.totp.encryption-key}") String encryptionKey) {
    this.key = new SecretKeySpec(sha256(encryptionKey), "AES");
  }

  /** Returns Base64(iv || ciphertext+tag). A fresh random IV is generated on every call. */
  public String encrypt(String plaintext) {
    try {
      byte[] iv = new byte[IV_BYTES];
      new SecureRandom().nextBytes(iv);
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
      byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
      ByteBuffer combined = ByteBuffer.allocate(iv.length + ciphertext.length);
      combined.put(iv).put(ciphertext);
      return Base64.getEncoder().encodeToString(combined.array());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Failed to encrypt TOTP secret", e);
    }
  }

  public String decrypt(String stored) {
    try {
      byte[] combined = Base64.getDecoder().decode(stored);
      byte[] iv = Arrays.copyOfRange(combined, 0, IV_BYTES);
      byte[] ciphertext = Arrays.copyOfRange(combined, IV_BYTES, combined.length);
      Cipher cipher = Cipher.getInstance(TRANSFORMATION);
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
      return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Failed to decrypt TOTP secret", e);
    }
  }

  private static byte[] sha256(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }
}
