package com.navigation.security.ldap;

import java.util.Set;

/**
 * An authenticated LDAP/AD identity, normalised away from directory specifics. Produced by
 * {@link LdapDirectory} after a successful bind and consumed by the role mapper + JIT provisioner.
 *
 * @param username    the login (used as the local {@code User.username})
 * @param email       the directory e-mail, may be null if the attribute is absent
 * @param displayName human-readable name, may be null
 * @param groups      raw LDAP group names the user belongs to (mapped to roles downstream)
 */
public record LdapUser(String username, String email, String displayName, Set<String> groups) {}
