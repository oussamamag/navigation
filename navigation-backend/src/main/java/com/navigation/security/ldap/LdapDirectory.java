package com.navigation.security.ldap;

import java.util.Optional;

/**
 * Abstraction over the LDAP/AD directory so the authentication flow is testable without a live
 * server. The real implementation ({@code SpringSecurityLdapDirectory}) only exists when
 * {@code navigation.ldap.enabled=true}; tests substitute a mock.
 */
public interface LdapDirectory {

  /**
   * Verify credentials against the directory (bind), returning the resolved identity + groups.
   *
   * @return the {@link LdapUser} on a successful bind, or empty when the credentials are rejected
   *     or the user cannot be found. Implementations must never throw on bad credentials.
   */
  Optional<LdapUser> authenticate(String username, String password);
}
