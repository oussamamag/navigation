package com.navigation.identity;

import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.RoleRepository;
import com.navigation.identity.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crée les comptes initiaux au démarrage, de façon idempotente.
 *
 * <ul>
 *   <li>{@code navigation.seed.enabled=true} (développement) : un compte par rôle, avec des mots de
 *       passe de démonstration connus. Ne jamais activer en production.</li>
 *   <li>Sinon : un seul compte {@code admin}, créé uniquement si
 *       {@code NAVIGATION_BOOTSTRAP_ADMIN_PASSWORD} est défini. Aucun mot de passe par défaut.</li>
 * </ul>
 *
 * <p>Les rôles et permissions viennent de Liquibase. Les mots de passe sont encodés en BCrypt ici.
 */
@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

  private static final int MIN_BOOTSTRAP_PASSWORD_LENGTH = 12;

  private final UserRepository users;
  private final RoleRepository roles;
  private final PasswordEncoder passwordEncoder;

  @Value("${navigation.seed.enabled:false}")
  private boolean seedEnabled;

  @Value("${navigation.bootstrap.admin-password:}")
  private String bootstrapAdminPassword;

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (seedEnabled) {
      // Comptes de démonstration : un par rôle (SPEC §2/§8), pour tester chaque chemin RBAC.
      seedUser("admin", "admin@navigation.local", "Admin@123", "ADMIN");
      seedUser("superviseur", "superviseur@navigation.local", "Super@1234", "SUPERVISEUR");
      seedUser("atc", "atc@navigation.local", "Atc@12345", "ATC");
      seedUser("piste", "piste@navigation.local", "Piste@1234", "PISTE");
      seedUser("ais", "ais@navigation.local", "Ais@12345", "AIS");
      seedUser("rh", "rh@navigation.local", "Rh@12345", "RH_FORMATION");
      seedUser("qualite", "qualite@navigation.local", "Qualite@1", "QUALITE");
      seedUser("consultation", "consultation@navigation.local", "Consult@1", "CONSULTATION");
      return;
    }
    bootstrapAdmin();
  }

  private void bootstrapAdmin() {
    if (bootstrapAdminPassword == null || bootstrapAdminPassword.isBlank()) {
      log.info("Aucun compte initial créé : NAVIGATION_BOOTSTRAP_ADMIN_PASSWORD n'est pas défini.");
      return;
    }
    if (bootstrapAdminPassword.length() < MIN_BOOTSTRAP_PASSWORD_LENGTH) {
      throw new IllegalStateException(
          "NAVIGATION_BOOTSTRAP_ADMIN_PASSWORD doit contenir au moins "
              + MIN_BOOTSTRAP_PASSWORD_LENGTH + " caractères.");
    }
    seedUser("admin", "admin@navigation.local", bootstrapAdminPassword, "ADMIN");
  }

  private void seedUser(String username, String email, String rawPassword, String roleCode) {
    if (users.existsByUsername(username)) {
      return;
    }
    Role role = roles.findByCode(roleCode)
        .orElseThrow(() -> new IllegalStateException(
            "Seed role missing (check Liquibase seed): " + roleCode));

    User user = new User();
    user.setUsername(username);
    user.setEmail(email);
    user.setPasswordHash(passwordEncoder.encode(rawPassword));
    user.setEnabled(true);
    user.getRoles().add(role);
    users.save(user);
    log.info("Seeded user '{}' with role {}", username, roleCode);
  }
}
