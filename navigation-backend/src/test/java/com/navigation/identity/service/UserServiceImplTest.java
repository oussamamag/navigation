package com.navigation.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.RoleRepository;
import com.navigation.identity.repository.UserRepository;
import com.navigation.identity.web.CreateUserRequest;
import com.navigation.identity.web.UpdateUserRequest;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

  @Mock private UserRepository users;
  @Mock private RoleRepository roles;
  @Mock private PasswordEncoder passwordEncoder;
  private AuditChangeTracker changeTracker;
  private UserServiceImpl service;

  @BeforeEach
  void setUp() {
    changeTracker = new AuditChangeTracker();
    service = new UserServiceImpl(users, roles, passwordEncoder, changeTracker);
  }

  @Test
  void createRejectsDuplicateUsername() {
    when(users.existsByUsername("admin")).thenReturn(true);

    assertThatThrownBy(() -> service.create(
        new CreateUserRequest("admin", "a@x.io", "password1", List.of("ADMIN"), true)))
        .isInstanceOf(ConflictException.class);
  }

  @Test
  void createEncodesPasswordAndResolvesRoles() {
    Role role = new Role();
    role.setCode("RH_FORMATION");
    when(users.existsByUsername("rh")).thenReturn(false);
    when(roles.findByCode("RH_FORMATION")).thenReturn(Optional.of(role));
    when(passwordEncoder.encode("password1")).thenReturn("ENCODED");
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    var response = service.create(
        new CreateUserRequest("rh", "rh@x.io", "password1", List.of("RH_FORMATION"), true));

    assertThat(response.username()).isEqualTo("rh");
    assertThat(response.roles()).containsExactly("RH_FORMATION");
    assertThat(response.enabled()).isTrue();
  }

  @Test
  void createFailsOnUnknownRole() {
    when(users.existsByUsername("x")).thenReturn(false);
    when(roles.findByCode(anyString())).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.create(
        new CreateUserRequest("x", "x@x.io", "password1", List.of("NOPE"), true)))
        .isInstanceOf(NotFoundException.class);
  }

  // --- before/after diff for the audit trail (SPEC §9.4) --------------------------------------

  private static User user() {
    User u = new User();
    u.setId(java.util.UUID.randomUUID());
    u.setUsername("rh");
    u.setEmail("rh@x.io");
    u.setPasswordHash("$2a$10$originalhash");
    u.setEnabled(true);
    Role role = new Role();
    role.setCode("RH_FORMATION");
    u.setRoles(new java.util.HashSet<>(List.of(role)));
    return u;
  }

  @Test
  void updateStagesChangedFieldsOnly() {
    User u = user();
    when(users.findById(u.getId())).thenReturn(Optional.of(u));
    Role newRole = new Role();
    newRole.setCode("QUALITE");
    when(roles.findByCode("QUALITE")).thenReturn(Optional.of(newRole));
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    service.update(u.getId(), new UpdateUserRequest("rh@x.io", List.of("QUALITE"), true));

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field).containsExactly("roles");
    assertThat(staged.get(0).oldValue()).isEqualTo("RH_FORMATION");
    assertThat(staged.get(0).newValue()).isEqualTo("QUALITE");
  }

  @Test
  void updateNeverCapturesThePasswordHash() {
    User u = user();
    when(users.findById(u.getId())).thenReturn(Optional.of(u));
    when(roles.findByCode("RH_FORMATION")).thenReturn(Optional.of(u.getRoles().iterator().next()));
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    service.update(u.getId(), new UpdateUserRequest("new@x.io", List.of("RH_FORMATION"), false));

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field).doesNotContain("passwordHash", "password");
    assertThat(staged).extracting(FieldChange::field).contains("email", "enabled");
  }

  @Test
  void updateWithNoActualChangeStagesNothing() {
    User u = user();
    when(users.findById(u.getId())).thenReturn(Optional.of(u));
    when(roles.findByCode("RH_FORMATION")).thenReturn(Optional.of(u.getRoles().iterator().next()));
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    service.update(u.getId(), new UpdateUserRequest("rh@x.io", List.of("RH_FORMATION"), true));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void changeStatusStagesEnabledTransition() {
    User u = user();
    when(users.findById(u.getId())).thenReturn(Optional.of(u));
    when(users.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

    service.changeStatus(u.getId(), false);

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).hasSize(1);
    assertThat(staged.get(0).field()).isEqualTo("enabled");
    assertThat(staged.get(0).oldValue()).isEqualTo("true");
    assertThat(staged.get(0).newValue()).isEqualTo("false");
  }

  @Test
  void updateOfUnknownUserStagesNothingAndFails() {
    java.util.UUID id = java.util.UUID.randomUUID();
    when(users.findById(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.update(id, new UpdateUserRequest("x@x.io", List.of(), true)))
        .isInstanceOf(NotFoundException.class);

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }
}
