package com.navigation.security.auth;

import com.navigation.identity.domain.Permission;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads a user and flattens their roles into authorities. Each user receives:
 * <ul>
 *   <li>{@code ROLE_<code>} for every role, and</li>
 *   <li>every permission {@code code} (e.g. {@code USERS:READ}, or {@code *}) across those roles.</li>
 * </ul>
 * These authorities are embedded in the JWT at login, so per-request checks stay stateless.
 */
@Service
@RequiredArgsConstructor
public class NavigationUserDetailsService implements UserDetailsService {

  private final UserRepository users;

  /**
   * {@code noRollbackFor}: an unknown username is a normal failed login, not an error. Without it,
   * the exception crossing this method marks the caller's login transaction rollback-only, and
   * Spring turns the expected 401 into a 500 at commit ("silently rolled back") — which also
   * revealed whether an account exists (unknown user → 500, wrong password → 401).
   */
  @Override
  @Transactional(readOnly = true, noRollbackFor = UsernameNotFoundException.class)
  public UserDetails loadUserByUsername(String username) {
    User user = users.findByUsername(username)
        .orElseThrow(() -> new UsernameNotFoundException("Unknown user: " + username));
    return org.springframework.security.core.userdetails.User.builder()
        .username(user.getUsername())
        .password(user.getPasswordHash())
        .disabled(!user.isEnabled())
        .authorities(authorities(user))
        .build();
  }

  /** Distinct authorities (role codes + permission codes) for a user. */
  public static List<SimpleGrantedAuthority> authorities(User user) {
    return user.getRoles().stream()
        .flatMap(role -> Stream.concat(
            Stream.of("ROLE_" + role.getCode()),
            role.getPermissions().stream().map(Permission::getCode)))
        .distinct()
        .map(SimpleGrantedAuthority::new)
        .toList();
  }
}
