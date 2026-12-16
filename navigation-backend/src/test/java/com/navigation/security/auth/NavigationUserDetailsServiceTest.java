package com.navigation.security.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.identity.domain.Permission;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

/** Pure unit test of role/permission flattening — no Spring context or DB. */
class NavigationUserDetailsServiceTest {

  @Test
  void flattensRolesAndPermissionsIntoDistinctAuthorities() {
    Permission read = permission("AGENTS:READ");
    Permission create = permission("AGENTS:CREATE");
    Role role = new Role();
    role.setCode("RH_FORMATION");
    role.setName("Responsable RH / Formation");
    role.setPermissions(Set.of(read, create));

    User user = new User();
    user.setUsername("rh");
    user.setRoles(Set.of(role));

    var authorities = NavigationUserDetailsService.authorities(user).stream()
        .map(GrantedAuthority::getAuthority)
        .collect(Collectors.toSet());

    assertThat(authorities)
        .containsExactlyInAnyOrder("ROLE_RH_FORMATION", "AGENTS:READ", "AGENTS:CREATE");
  }

  private static Permission permission(String code) {
    Permission p = new Permission();
    p.setCode(code);
    return p;
  }

  /**
   * Un identifiant inconnu doit donner 401, comme un mauvais mot de passe — pas 500. Pour cela, la
   * transaction de la recherche d'utilisateur ne doit pas marquer la transaction de connexion
   * « à annuler » quand l'utilisateur n'existe pas.
   */
  @Test
  void anUnknownUserDoesNotMarkTheLoginTransactionRollbackOnly() throws Exception {
    org.springframework.transaction.annotation.Transactional tx = NavigationUserDetailsService.class
        .getMethod("loadUserByUsername", String.class)
        .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
    assertThat(tx.noRollbackFor()).contains(
        org.springframework.security.core.userdetails.UsernameNotFoundException.class);
  }
}
