package com.navigation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Test d'intégration : démarre le contexte Spring complet sur un PostgreSQL réel (pgvector) et laisse
 * Hibernate valider le schéma Liquibase (ddl-auto=validate). Il aurait détecté le décalage
 * outlier_sigma (numeric contre double) avant le premier démarrage.
 *
 * <p>Ce test est <b>désactivé par défaut</b>. Pour l'activer, fournir une base PostgreSQL vide et :
 * <pre>
 *   NAVIGATION_IT_DB=true NAVIGATION_DB_URL=jdbc:postgresql://localhost:5442/navigation_it
 *   NAVIGATION_DB_USER=navigation NAVIGATION_DB_PASSWORD=... mvn test -Dtest=NavigationContextTest
 * </pre>
 * Testcontainers n'est pas utilisé : sur ce poste, il ne trouve pas le démon Docker Desktop.
 * En CI, il suffit de fournir un service PostgreSQL et la variable NAVIGATION_IT_DB.
 */
@EnabledIfEnvironmentVariable(named = "NAVIGATION_IT_DB", matches = "true")
@SpringBootTest(properties = {
    "navigation.security.jwt.secret=ci-test-secret-value-32-bytes-minimum-ok",
    // Added alongside MFA (SPEC §9.1): SecretsGuard now also refuses to start without this one.
    "navigation.security.totp.encryption-key=ci-test-totp-key-32-bytes-minimum-ok",
    "navigation.seed.enabled=false",
    "navigation.bootstrap.admin-password=Bootstrap-Test-2026"
})
class NavigationContextTest {

  @Autowired
  private JdbcTemplate jdbc;

  @Test
  void schemaMigrationsAreAppliedAndValidated() {
    Integer applied = jdbc.queryForObject(
        "SELECT count(*) FROM databasechangelog WHERE id = '0026-anomaly-settings-outlier-sigma-double'",
        Integer.class);
    assertThat(applied).isEqualTo(1);
  }

  @Test
  void onlyBootstrapAdminIsCreatedWhenSeedIsDisabled() {
    Integer admins = jdbc.queryForObject(
        "SELECT count(*) FROM users WHERE username = 'admin'", Integer.class);
    assertThat(admins).isEqualTo(1);
    Integer demoAccounts = jdbc.queryForObject(
        "SELECT count(*) FROM users WHERE username IN ('atc','piste','consultation')", Integer.class);
    assertThat(demoAccounts).isZero();
  }
}
