package com.navigation.security.auth;

import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.auth.dto.MfaDtos.MfaSetupResponse;
import com.navigation.security.auth.dto.MfaDtos.MfaStatusResponse;
import com.navigation.security.crypto.TotpSecretCipher;
import dev.samstevens.totp.code.CodeVerifier;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.exceptions.QrGenerationException;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.qr.QrGenerator;
import dev.samstevens.totp.qr.ZxingPngQrGenerator;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.secret.SecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * TOTP-based MFA, RFC 6238 (SPEC §9.1 "authentification forte" — previously ABSENT).
 *
 * <p>Enrollment is two steps, both self-service on one's own account ({@code isAuthenticated()},
 * same convention as {@code UserController#changeOwnPassword} — not RBAC-matrix-gated):
 * {@link #setup} generates a new secret and a QR code but does not turn MFA on yet; the user must
 * prove they actually captured it by submitting one valid code via {@link #confirm}. Disabling
 * ({@link #disable}) requires both the current password and a valid TOTP code, not a bare toggle,
 * so a stolen session alone cannot turn protection off.
 *
 * <p>Uses {@code dev.samstevens.totp} (RFC 6238, the same algorithm Google Authenticator / Authy
 * implement) for secret generation, QR rendering and code verification — no hand-rolled HMAC-OTP.
 * The secret itself is encrypted at rest via {@link TotpSecretCipher}.
 */
@Service
@RequiredArgsConstructor
public class MfaService {

  private final UserRepository users;
  private final TotpSecretCipher cipher;
  private final PasswordEncoder passwordEncoder;

  private final SecretGenerator secretGenerator = new DefaultSecretGenerator();
  private final QrGenerator qrGenerator = new ZxingPngQrGenerator();
  private final CodeVerifier codeVerifier =
      new DefaultCodeVerifier(new DefaultCodeGenerator(HashingAlgorithm.SHA1), new SystemTimeProvider());

  @Value("${navigation.security.totp.issuer:Navigation}")
  private String issuer;

  @Transactional
  public MfaSetupResponse setup(String username) {
    User user = requireUser(username);
    if (user.isMfaEnabled()) {
      throw new ConflictException(
          "La double authentification est déjà activée. Désactivez-la avant de régénérer un secret.");
    }
    String rawSecret = secretGenerator.generate();
    user.setMfaSecretEncrypted(cipher.encrypt(rawSecret));
    users.save(user);

    QrData data = new QrData.Builder()
        .label(user.getUsername())
        .secret(rawSecret)
        .issuer(issuer)
        .algorithm(HashingAlgorithm.SHA1)
        .digits(6)
        .period(30)
        .build();
    try {
      byte[] png = qrGenerator.generate(data);
      String dataUri = "data:" + qrGenerator.getImageMimeType() + ";base64,"
          + Base64.getEncoder().encodeToString(png);
      return new MfaSetupResponse(rawSecret, dataUri);
    } catch (QrGenerationException e) {
      throw new IllegalStateException("Impossible de générer le code QR MFA", e);
    }
  }

  @Transactional
  public void confirm(String username, String code) {
    User user = requireUser(username);
    if (user.isMfaEnabled()) {
      throw new ConflictException("La double authentification est déjà activée.");
    }
    if (!codeVerifier.isValidCode(pendingSecret(user), code)) {
      throw new BadRequestException("Code de vérification invalide.");
    }
    user.setMfaEnabled(true);
    users.save(user);
  }

  @Transactional
  public void disable(String username, String currentPassword, String code) {
    User user = requireUser(username);
    if (!user.isMfaEnabled()) {
      throw new ConflictException("La double authentification n'est pas activée.");
    }
    if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
      throw new BadRequestException("Mot de passe actuel incorrect.");
    }
    if (!codeVerifier.isValidCode(pendingSecret(user), code)) {
      throw new BadRequestException("Code de vérification invalide.");
    }
    user.setMfaEnabled(false);
    user.setMfaSecretEncrypted(null);
    users.save(user);
  }

  @Transactional(readOnly = true)
  public MfaStatusResponse status(String username) {
    return new MfaStatusResponse(requireUser(username).isMfaEnabled());
  }

  /** Used by {@code AuthService} during step 2 of an MFA login. */
  @Transactional(readOnly = true)
  public boolean verifyCode(User user, String code) {
    return user.getMfaSecretEncrypted() != null
        && codeVerifier.isValidCode(cipher.decrypt(user.getMfaSecretEncrypted()), code);
  }

  private String pendingSecret(User user) {
    if (user.getMfaSecretEncrypted() == null) {
      throw new ConflictException("Aucun secret MFA en attente. Relancez l'activation.");
    }
    return cipher.decrypt(user.getMfaSecretEncrypted());
  }

  private User requireUser(String username) {
    return users.findByUsername(username)
        .orElseThrow(() -> new NotFoundException("User not found: " + username));
  }
}
