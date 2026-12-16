package com.navigation.identity.service;

import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.DiffBuilder;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.RoleRepository;
import com.navigation.identity.repository.UserRepository;
import com.navigation.identity.web.CreateUserRequest;
import com.navigation.identity.web.UpdateUserRequest;
import com.navigation.identity.web.UserResponse;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

  private final UserRepository users;
  private final RoleRepository roles;
  private final PasswordEncoder passwordEncoder;
  private final AuditChangeTracker changeTracker;

  @Override
  @Transactional(readOnly = true)
  public List<UserResponse> list() {
    return users.findAll().stream().map(UserServiceImpl::toResponse).toList();
  }

  @Override
  @Transactional(readOnly = true)
  public UserResponse get(UUID id) {
    return toResponse(require(id));
  }

  @Override
  @Transactional
  public UserResponse create(CreateUserRequest request) {
    if (users.existsByUsername(request.username())) {
      throw new ConflictException("Username already exists: " + request.username());
    }
    User user = new User();
    user.setUsername(request.username());
    user.setEmail(request.email());
    user.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setEnabled(request.enabled() == null || request.enabled());
    user.setRoles(resolveRoles(request.roleCodes()));
    return toResponse(users.save(user));
  }

  @Override
  @Transactional
  public UserResponse update(UUID id, UpdateUserRequest request) {
    User user = require(id);
    if (!request.enabled()) {
      guardAgainstSelf(user, "deactivate");
    }
    Set<Role> newRoles = resolveRoles(request.roleCodes());
    // Before/after field diff for the audit trail (SPEC §9.4). The password hash is never part of
    // this diff — it has its own dedicated reset/change-password actions, and neither the hash nor
    // any derived value belongs in a human-readable audit log.
    List<FieldChange> changes = new DiffBuilder()
        .diff("email", user.getEmail(), request.email())
        .diff("enabled", user.isEnabled(), request.enabled())
        .diff("roles", rolesToString(user.getRoles()), rolesToString(newRoles))
        .build();
    user.setEmail(request.email());
    user.setEnabled(request.enabled());
    user.setRoles(newRoles);
    UserResponse response = toResponse(users.save(user));
    changeTracker.stage(changes);
    return response;
  }

  @Override
  @Transactional
  public UserResponse changeStatus(UUID id, boolean enabled) {
    User user = require(id);
    if (!enabled) {
      guardAgainstSelf(user, "deactivate");
    }
    List<FieldChange> changes = new DiffBuilder().diff("enabled", user.isEnabled(), enabled).build();
    user.setEnabled(enabled);
    UserResponse response = toResponse(users.save(user));
    changeTracker.stage(changes);
    return response;
  }

  @Override
  @Transactional
  public void resetPassword(UUID id, String newPassword) {
    User user = require(id);
    user.setPasswordHash(passwordEncoder.encode(newPassword));
    users.save(user);
  }

  @Override
  @Transactional
  public void changeOwnPassword(String username, String currentPassword, String newPassword) {
    User user = users.findByUsername(username)
        .orElseThrow(() -> new NotFoundException("User not found: " + username));
    if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
      throw new BadRequestException("Mot de passe actuel incorrect.");
    }
    user.setPasswordHash(passwordEncoder.encode(newPassword));
    users.save(user);
  }

  @Override
  @Transactional
  public void delete(UUID id) {
    User user = require(id);
    guardAgainstSelf(user, "delete");
    users.delete(user);
  }

  // --- helpers -------------------------------------------------------------

  private User require(UUID id) {
    return users.findById(id)
        .orElseThrow(() -> new NotFoundException("User not found: " + id));
  }

  private Set<Role> resolveRoles(List<String> codes) {
    return codes.stream()
        .map(code -> roles.findByCode(code)
            .orElseThrow(() -> new NotFoundException("Unknown role: " + code)))
        .collect(Collectors.toSet());
  }

  /** Prevent an admin from locking themselves out. */
  private void guardAgainstSelf(User target, String action) {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null && target.getUsername().equals(auth.getName())) {
      throw new ConflictException("You cannot " + action + " your own account.");
    }
  }

  private static String rolesToString(Set<Role> roleSet) {
    return roleSet.stream().map(Role::getCode).sorted().collect(Collectors.joining(","));
  }

  static UserResponse toResponse(User u) {
    return new UserResponse(
        u.getId(),
        u.getUsername(),
        u.getEmail(),
        u.isEnabled(),
        u.getRoles().stream().map(Role::getCode).sorted().toList());
  }
}
