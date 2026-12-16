package com.navigation.identity.web;

import com.navigation.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** User management (SPEC §9.2). Every endpoint is guarded server-side per the RBAC matrix. */
@Tag(name = "Users")
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

  private final UserService userService;

  @Operation(summary = "List users")
  @GetMapping
  @PreAuthorize("hasPermission('USERS','READ')")
  public List<UserResponse> list() {
    return userService.list();
  }

  @Operation(summary = "Get a user")
  @GetMapping("/{id}")
  @PreAuthorize("hasPermission('USERS','READ')")
  public UserResponse get(@PathVariable UUID id) {
    return userService.get(id);
  }

  @Operation(summary = "Create a user")
  @PostMapping
  @PreAuthorize("hasPermission('USERS','CREATE')")
  @ResponseStatus(HttpStatus.CREATED)
  public UserResponse create(@Valid @RequestBody CreateUserRequest request) {
    return userService.create(request);
  }

  @Operation(summary = "Update a user (email, roles, status)")
  @PutMapping("/{id}")
  @PreAuthorize("hasPermission('USERS','UPDATE')")
  public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
    return userService.update(id, request);
  }

  @Operation(summary = "Activate / deactivate a user")
  @PutMapping("/{id}/status")
  @PreAuthorize("hasPermission('USERS','UPDATE')")
  public UserResponse changeStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) {
    return userService.changeStatus(id, request.enabled());
  }

  @Operation(summary = "Reset a user's password")
  @PutMapping("/{id}/password")
  @PreAuthorize("hasPermission('USERS','UPDATE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void resetPassword(@PathVariable UUID id, @Valid @RequestBody ChangePasswordRequest request) {
    userService.resetPassword(id, request.newPassword());
  }

  @Operation(summary = "Change my own password (SPEC §9.1 self-service)")
  @PutMapping("/me/password")
  @PreAuthorize("isAuthenticated()")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changeOwnPassword(
      @Valid @RequestBody SelfChangePasswordRequest request, Principal principal) {
    userService.changeOwnPassword(principal.getName(), request.currentPassword(), request.newPassword());
  }

  @Operation(summary = "Delete a user")
  @DeleteMapping("/{id}")
  @PreAuthorize("hasPermission('USERS','DELETE')")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID id) {
    userService.delete(id);
  }
}
