package com.navigation.security.ldap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.RoleRepository;
import com.navigation.identity.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * JIT provisioning (SPEC §3.2). Verifies that a first LDAP login creates a local user with the
 * mapped roles + a non-guessable local password, that a subsequent login syncs an existing user
 * (e-mail + role set) instead of duplicating, and that an unknown mapped role is skipped rather than
 * failing the whole login.
 */
@ExtendWith(MockitoExtension.class)
class LdapUserProvisionerTest {

  @Mock private UserRepository users;
  @Mock private RoleRepository roles;
  @Mock private PasswordEncoder passwordEncoder;

  private LdapUserProvisioner provisioner;

  @BeforeEach
  void setUp() {
    LdapProperties props = new LdapProperties();
    Map<String, String> mappings = new LinkedHashMap<>();
    mappings.put("controllers", "ATC");
    mappings.put("admins", "ADMIN");
    props.setGroupRoleMappings(mappings);
    props.setDefaultRole("CONSULTATION");
    LdapRoleMapper mapper = new LdapRoleMapper(props);
    provisioner = new LdapUserProvisioner(users, roles, mapper, passwordEncoder);

    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
  }

  private static Role role(String code) {
    Role r = new Role();
    r.setCode(code);
    r.setName(code);
    return r;
  }

  @Test
  void createsNewUserWithMappedRolesAndRandomPassword() {
    when(users.findByUsername("jdoe")).thenReturn(Optional.empty());
    when(roles.findByCode("ATC")).thenReturn(Optional.of(role("ATC")));
    when(passwordEncoder.encode(any())).thenReturn("ENCODED");

    User result = provisioner.provision(
        new LdapUser("jdoe", "jdoe@corp.mil", "John Doe", Set.of("controllers")));

    assertThat(result.getUsername()).isEqualTo("jdoe");
    assertThat(result.getEmail()).isEqualTo("jdoe@corp.mil");
    assertThat(result.getPasswordHash()).isEqualTo("ENCODED");
    assertThat(result.isEnabled()).isTrue();
    assertThat(result.getRoles()).extracting(Role::getCode).containsExactly("ATC");
    verify(passwordEncoder).encode(any());
  }

  @Test
  void syncsExistingUserWithoutCreatingDuplicateOrResettingPassword() {
    User existing = new User();
    existing.setUsername("jdoe");
    existing.setEmail("old@corp.mil");
    existing.setPasswordHash("KEEP-ME");
    existing.setEnabled(true);
    existing.getRoles().add(role("CONSULTATION"));
    when(users.findByUsername("jdoe")).thenReturn(Optional.of(existing));
    when(roles.findByCode("ADMIN")).thenReturn(Optional.of(role("ADMIN")));

    User result = provisioner.provision(
        new LdapUser("jdoe", "new@corp.mil", "John Doe", Set.of("admins")));

    assertThat(result.getEmail()).isEqualTo("new@corp.mil");
    assertThat(result.getPasswordHash()).isEqualTo("KEEP-ME");
    assertThat(result.getRoles()).extracting(Role::getCode).containsExactly("ADMIN");
    verify(passwordEncoder, never()).encode(any());
  }

  @Test
  void skipsUnknownMappedRoleInsteadOfFailing() {
    when(users.findByUsername("jdoe")).thenReturn(Optional.empty());
    when(roles.findByCode("ATC")).thenReturn(Optional.empty()); // role not seeded
    when(passwordEncoder.encode(any())).thenReturn("ENCODED");

    User result = provisioner.provision(
        new LdapUser("jdoe", "jdoe@corp.mil", "John Doe", Set.of("controllers")));

    ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
    verify(users).save(saved.capture());
    assertThat(saved.getValue().getRoles()).isEmpty();
    assertThat(result.getUsername()).isEqualTo("jdoe");
  }

  @Test
  void synthesisesPlaceholderEmailWhenDirectoryHasNone() {
    when(users.findByUsername("jdoe")).thenReturn(Optional.empty());
    when(roles.findByCode(any())).thenReturn(Optional.of(role("CONSULTATION")));
    when(passwordEncoder.encode(any())).thenReturn("ENCODED");

    User result = provisioner.provision(new LdapUser("jdoe", null, null, Set.of()));

    assertThat(result.getEmail()).isEqualTo("jdoe@ldap.local");
    assertThat(result.getRoles()).extracting(Role::getCode).containsExactly("CONSULTATION");
  }
}
