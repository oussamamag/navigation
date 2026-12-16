package com.navigation.identity.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A fine-grained permission. {@code code} is the authority string checked by
 * {@link com.navigation.security.rbac.NavigationPermissionEvaluator}: either {@code MODULE:ACTION}
 * (e.g. {@code USERS:READ}), the module wildcard {@code MODULE:ADMIN}, or the global {@code *}.
 */
@Entity
@Table(name = "permissions")
@Getter
@Setter
public class Permission extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 64)
  private String code;

  @Column(name = "description", length = 255)
  private String description;
}
