package com.navigation.security.ldap;

import com.navigation.audit.service.AuditService;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.security.auth.NavigationUserDetailsService;
import com.navigation.security.auth.dto.LoginRequest;
import com.navigation.security.auth.dto.TokenResponse;
import com.navigation.security.auth.dto.UserSummary;
import com.navigation.security.jwt.JwtService;
import com.navigation.security.session.SessionService;
import com.navigation.security.session.domain.UserSession;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * LDAP/AD login use-case (Phase 3E). Binds against the directory, JIT-provisions/syncs the local
 * user, then issues the same Navigation JWT the local login uses — so downstream RBAC is identical
 * regardless of credential source.
 *
 * <p>The directory bean is present only when {@code navigation.ldap.enabled=true}; injected via
 * {@link ObjectProvider} so this service still wires when LDAP is off. A login attempt while
 * disabled yields {@code 503}, and a rejected bind yields {@code 401} — the resolved username is
 * audited on success (data-sensitive action, SPEC §6.1).
 */
@Service
@RequiredArgsConstructor
public class LdapAuthService {

  private final ObjectProvider<LdapDirectory> directoryProvider;
  private final LdapUserProvisioner provisioner;
  private final JwtService jwtService;
  private final AuditService auditService;
  private final LdapProperties props;
  private final SessionService sessionService;

  @Transactional
  public TokenResponse login(LoginRequest request) {
    if (!props.isEnabled()) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "LDAP authentication is not enabled");
    }
    LdapDirectory directory = directoryProvider.getIfAvailable();
    if (directory == null) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "LDAP authentication is not available");
    }

    LdapUser ldapUser = directory.authenticate(request.username(), request.password())
        .orElseThrow(() -> new BadCredentialsException("Invalid LDAP credentials"));

    User user = provisioner.provision(ldapUser);
    List<String> authorities = NavigationUserDetailsService.authorities(user).stream()
        .map(GrantedAuthority::getAuthority)
        .toList();

    UserSession session = sessionService.create(user, Duration.ofSeconds(jwtService.getExpirySeconds()));
    String token = jwtService.generateToken(user.getUsername(), authorities, session.getId());
    auditService.record(user.getUsername(), "LOGIN_LDAP", "POST",
        "/api/v1/auth/ldap/login", 200, null);
    return new TokenResponse(token, "Bearer", jwtService.getExpirySeconds(), summary(user,
        authorities));
  }

  private static UserSummary summary(User user, List<String> authorities) {
    List<String> roles = user.getRoles().stream().map(Role::getCode).sorted().toList();
    List<String> permissions = authorities.stream()
        .filter(a -> !a.startsWith("ROLE_"))
        .sorted()
        .toList();
    return new UserSummary(user.getUsername(), user.getEmail(), roles, permissions);
  }
}
