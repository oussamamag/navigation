package com.navigation.security.ldap;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import javax.naming.directory.DirContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.ldap.core.DirContextOperations;
import org.springframework.ldap.core.support.DefaultDirObjectFactory;
import org.springframework.ldap.core.support.LdapContextSource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.ldap.search.FilterBasedLdapUserSearch;
import org.springframework.security.ldap.userdetails.DefaultLdapAuthoritiesPopulator;
import org.springframework.stereotype.Component;

/**
 * Real LDAP/AD directory backed by Spring Security LDAP. Created <b>only</b> when
 * {@code navigation.ldap.enabled=true} ({@link ConditionalOnProperty}), so when the feature is off this
 * bean is absent and the local JWT login is the sole authentication path.
 *
 * <p>Nothing connects at application startup: the context source is configured lazily and a socket
 * is only opened on an actual {@link #authenticate} call. Authentication is a real bind: we resolve
 * the user entry with the service account, then rebind as that user with the supplied password —
 * a failed rebind means bad credentials (returned as an empty Optional, never an exception).
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "navigation.ldap", name = "enabled", havingValue = "true")
public class SpringSecurityLdapDirectory implements LdapDirectory {

  private final LdapProperties props;
  private final LdapContextSource contextSource;
  private final FilterBasedLdapUserSearch userSearch;
  private final DefaultLdapAuthoritiesPopulator authoritiesPopulator;

  public SpringSecurityLdapDirectory(LdapProperties props) {
    this.props = props;
    this.contextSource = new LdapContextSource();
    contextSource.setUrl(props.getUrl());
    contextSource.setBase(props.getBaseDn());
    contextSource.setUserDn(props.getManagerDn());
    contextSource.setPassword(props.getManagerPassword());
    contextSource.setDirObjectFactory(DefaultDirObjectFactory.class);
    contextSource.afterPropertiesSet();

    this.userSearch = new FilterBasedLdapUserSearch(
        props.getUserSearchBase(), props.getUserSearchFilter(), contextSource);

    this.authoritiesPopulator =
        new DefaultLdapAuthoritiesPopulator(contextSource, props.getGroupSearchBase());
    authoritiesPopulator.setGroupSearchFilter(props.getGroupSearchFilter());
    authoritiesPopulator.setGroupRoleAttribute(props.getGroupRoleAttribute());
    // We map raw group names to Navigation roles ourselves, so keep the group values verbatim.
    authoritiesPopulator.setConvertToUpperCase(false);
    authoritiesPopulator.setRolePrefix("");
    log.info("LDAP authentication ENABLED against {} (base {})", props.getUrl(), props.getBaseDn());
  }

  @Override
  public Optional<LdapUser> authenticate(String username, String password) {
    if (username == null || username.isBlank() || password == null || password.isEmpty()) {
      return Optional.empty();
    }
    try {
      DirContextOperations userData = userSearch.searchForUser(username);
      String userDn = userData.getNameInNamespace();

      // Verify the password by binding as the user; getContext throws on a bad password.
      DirContext bound = contextSource.getContext(userDn, password);
      org.springframework.ldap.support.LdapUtils.closeContext(bound);

      Set<String> groups = authoritiesPopulator.getGrantedAuthorities(userData, username).stream()
          .map(GrantedAuthority::getAuthority)
          .collect(Collectors.toUnmodifiableSet());

      return Optional.of(new LdapUser(
          username,
          userData.getStringAttribute(props.getEmailAttribute()),
          userData.getStringAttribute(props.getDisplayNameAttribute()),
          groups));
    } catch (RuntimeException e) {
      // Bad credentials, unknown user, or directory error — treat uniformly as auth failure.
      log.debug("LDAP authentication failed for '{}': {}", username, e.getMessage());
      return Optional.empty();
    }
  }
}
