package com.navigation.security.ldap;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Maps a user's LDAP/AD group names to Navigation role codes using {@code navigation.ldap.group-role-mappings}
 * (SPEC §3.2). Matching is case-insensitive. When no group maps to any role, the configured
 * {@code default-role} is granted so the user stays authenticated but least-privileged; if no
 * default is configured, the result is empty (the caller decides whether that is a login refusal).
 */
@Component
@RequiredArgsConstructor
public class LdapRoleMapper {

  private final LdapProperties props;

  /** Resolve the Navigation role codes for the given LDAP groups. Never returns null. */
  public Set<String> rolesFor(Set<String> ldapGroups) {
    Map<String, String> mappings = props.getGroupRoleMappings();
    Set<String> roles = new LinkedHashSet<>();
    if (ldapGroups != null && mappings != null) {
      for (String group : ldapGroups) {
        if (group == null) {
          continue;
        }
        mappings.entrySet().stream()
            .filter(e -> e.getKey().equalsIgnoreCase(group.trim()))
            .findFirst()
            .ifPresent(e -> roles.add(e.getValue().trim().toUpperCase(Locale.ROOT)));
      }
    }
    if (roles.isEmpty() && StringUtils.hasText(props.getDefaultRole())) {
      roles.add(props.getDefaultRole().trim().toUpperCase(Locale.ROOT));
    }
    return roles;
  }
}
