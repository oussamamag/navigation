package com.navigation.security;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Refuse de démarrer avec un secret absent, trop court, ou égal à la valeur de développement
 * (hors mode démonstration). Évite qu'un déploiement tourne silencieusement avec un secret connu.
 * Couvre le secret JWT et, depuis l'ajout du MFA (SPEC §9.1), la clé de chiffrement des secrets
 * TOTP au repos ({@code users.mfa_secret_encrypted}, voir {@code TotpSecretCipher}) — même règle,
 * même raisonnement : pas de valeur par défaut utilisable en production.
 */
@Slf4j
@Component
public class SecretsGuard {

  private static final int MIN_SECRET_BYTES = 32;
  private static final String DEV_SECRET_PREFIX = "dev-only-change-me";

  @Value("${navigation.security.jwt.secret:}")
  private String jwtSecret;

  @Value("${navigation.security.totp.encryption-key:}")
  private String totpEncryptionKey;

  @Value("${navigation.seed.enabled:false}")
  private boolean seedEnabled;

  @PostConstruct
  void verify() {
    requireStrongSecret("NAVIGATION_JWT_SECRET", jwtSecret);
    log.info("Secret JWT vérifié.");
    requireStrongSecret("NAVIGATION_TOTP_ENCRYPTION_KEY", totpEncryptionKey);
    log.info("Clé de chiffrement TOTP vérifiée.");
  }

  private void requireStrongSecret(String envName, String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(
          envName + " est absent. Définissez-le avant le démarrage (32 caractères minimum).");
    }
    if (value.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalStateException(envName + " est trop court : 32 octets minimum.");
    }
    if (value.startsWith(DEV_SECRET_PREFIX) && !seedEnabled) {
      throw new IllegalStateException(
          envName + " contient la valeur de développement. Refus de démarrer hors "
              + "mode démonstration (NAVIGATION_SEED_ENABLED=true).");
    }
  }
}
