package com.navigation.identity.web;

import com.navigation.identity.domain.Permission;
import com.navigation.identity.domain.Role;
import com.navigation.identity.repository.RoleRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only roles catalog — feeds the user-admin role picker. Guarded by {@code USERS:READ}. */
@Tag(name = "Roles")
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
public class RoleController {

  private final RoleRepository roles;

  @Operation(summary = "List roles with their permissions")
  @GetMapping
  @PreAuthorize("hasPermission('USERS','READ')")
  @Transactional(readOnly = true)
  public List<RoleResponse> list() {
    return roles.findAll().stream()
        .sorted(Comparator.comparing(Role::getCode))
        .map(r -> new RoleResponse(
            r.getCode(),
            r.getName(),
            r.getPermissions().stream().map(Permission::getCode).sorted().toList()))
        .toList();
  }
}
