package com.navigation.security.ldap;

import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.RoleRepository;
import com.navigation.identity.repository.UserRepository;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Just-in-time provisioning of a local {@link User} from an LDAP/AD identity (SPEC §3.2). On first
 * LDAP login the account is created; on subsequent logins it is synced (e-mail + role set). This
 * keeps every downstream module — which authorises against local roles/permissions — unchanged.
 *
 * <p>The local password is set to a random un-guessable value the user can never bind with (LDAP is
 * their credential source). Unknown mapped role codes are skipped with a warning rather than failing
 * the login, so a directory misconfiguration never locks a user out entirely.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LdapUserProvisioner {

  private final UserRepository users;
  private final RoleRepository roles;
  private final LdapRoleMapper roleMapper;
  private final PasswordEncoder passwordEncoder;

  /** Create or update the local user mirroring the LDAP identity; returns the persisted user. */
  @Transactional
  public User provision(LdapUser ldapUser) {
    Set<String> roleCodes = roleMapper.rolesFor(ldapUser.groups());
    Set<Role> resolved = resolveRoles(roleCodes);

    User user = users.findByUsername(ldapUser.username()).orElseGet(() -> {
      User created = new User();
      created.setUsername(ldapUser.username());
      // Local login is impossible for provisioned users: random, never-communicated password.
      created.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
      created.setEnabled(true);
      log.info("JIT-provisioning new LDAP user '{}'", ldapUser.username());
      return created;
    });

    // Sync mutable attributes on every login.
    if (StringUtils.hasText(ldapUser.email())) {
      user.setEmail(ldapUser.email());
    } else if (!StringUtils.hasText(user.getEmail())) {
      // Directory carried no e-mail and none stored — synthesise a stable placeholder to satisfy
      // the NOT NULL / unique constraint without inventing a real address.
      user.setEmail(ldapUser.username() + "@ldap.local");
    }
    user.getRoles().clear();
    user.getRoles().addAll(resolved);
    return users.save(user);
  }

  private Set<Role> resolveRoles(Set<String> roleCodes) {
    Set<Role> resolved = new LinkedHashSet<>();
    for (String code : roleCodes) {
      roles.findByCode(code).ifPresentOrElse(
          resolved::add,
          () -> log.warn("LDAP group mapped to unknown Navigation role '{}' — skipping", code));
    }
    return resolved;
  }
}
