package com.navigation.identity.service;

import com.navigation.identity.web.CreateUserRequest;
import com.navigation.identity.web.UpdateUserRequest;
import com.navigation.identity.web.UserResponse;
import java.util.List;
import java.util.UUID;

public interface UserService {

  List<UserResponse> list();

  UserResponse get(UUID id);

  UserResponse create(CreateUserRequest request);

  UserResponse update(UUID id, UpdateUserRequest request);

  UserResponse changeStatus(UUID id, boolean enabled);

  void resetPassword(UUID id, String newPassword);

  /** Self-service change for the caller's own account; throws if {@code currentPassword} is wrong. */
  void changeOwnPassword(String username, String currentPassword, String newPassword);

  void delete(UUID id);
}
