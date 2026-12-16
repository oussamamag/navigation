package com.navigation.security.rbac;

import java.io.Serializable;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * Backs {@code @PreAuthorize("hasPermission('MODULE','ACTION')")}.
 *
 * <p>A user holds a permission when their authorities contain {@code MODULE:ACTION}, the
 * module-admin wildcard {@code MODULE:ADMIN}, or the global wildcard {@code *}. Authorities come
 * from the JWT in Phase 0; from Phase 1B they are resolved from the roles/permissions tables
 * (SPEC §8 RBAC matrix). The evaluation logic here does not change — only how authorities are loaded.
 */
@Component
public class NavigationPermissionEvaluator implements PermissionEvaluator {

  @Override
  public boolean hasPermission(Authentication auth, Object targetDomainObject, Object permission) {
    if (auth == null || targetDomainObject == null || permission == null) {
      return false;
    }
    return hasAuthority(auth, targetDomainObject.toString(), permission.toString());
  }

  @Override
  public boolean hasPermission(Authentication auth, Serializable targetId, String targetType,
      Object permission) {
    if (auth == null || targetType == null || permission == null) {
      return false;
    }
    return hasAuthority(auth, targetType, permission.toString());
  }

  private boolean hasAuthority(Authentication auth, String module, String action) {
    String required = (module + ":" + action).toUpperCase();
    String moduleAdmin = (module + ":ADMIN").toUpperCase();
    for (GrantedAuthority ga : auth.getAuthorities()) {
      String a = ga.getAuthority().toUpperCase();
      if (a.equals(required) || a.equals(moduleAdmin) || a.equals("*")) {
        return true;
      }
    }
    return false;
  }
}
