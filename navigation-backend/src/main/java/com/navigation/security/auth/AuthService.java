package com.navigation.security.auth;

import com.navigation.audit.service.AuditService;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.auth.dto.LoginRequest;
import com.navigation.security.auth.dto.LoginResponse;
import com.navigation.security.auth.dto.MfaVerifyRequest;
import com.navigation.security.auth.dto.TokenResponse;
import com.navigation.security.auth.dto.UserSummary;
import com.navigation.security.jwt.JwtService;
import com.navigation.security.session.SessionService;
import com.navigation.security.session.domain.UserSession;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authentication use-cases: verify credentials, issue JWTs, expose the current identity.
 *
 * <p>Login is two steps when the account has MFA enabled (SPEC §9.1): {@link #login} verifies the
 * password and, if MFA is on, returns a short-lived challenge token instead of a real JWT; the
 * client then calls {@link #verifyMfa} with that token plus a 6-digit TOTP code to get the actual
 * JWT. Both the direct (non-MFA) and post-MFA paths end up in {@link #issueFullToken}, which also
 * creates the session row backing session-management (list/revoke, SPEC §9.1).
 */
@Service
@RequiredArgsConstructor
public class AuthService {

  /** Brute-force protection: lock the account after this many consecutive failures. Reused as-is
   * for repeated bad TOTP codes during step 2 — a wrong 6-digit guess is still a failed login
   * attempt against the same account and deserves the same lockout, not a separate counter. */
  private static final int MAX_FAILED_ATTEMPTS = 5;

  private static final Duration LOCKOUT_DURATION = Duration.ofMinutes(15);
  private static final String MFA_VERIFY_PATH = "/api/v1/auth/mfa/verify";

  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final UserRepository users;
  private final AuditService auditService;
  private final SessionService sessionService;
  private final MfaService mfaService;

  /**
   * Verify credentials and either return a signed JWT (no MFA) or an MFA challenge (MFA enabled).
   * {@code noRollbackFor}: a failed attempt must still be recorded (and committed) even though
   * the method exits by throwing — otherwise Spring's default rollback-on-RuntimeException undoes
   * the failure counter along with it and lockout never engages.
   */
  @Transactional(noRollbackFor = AuthenticationException.class)
  public LoginResponse login(LoginRequest request) {
    User user = users.findByUsername(request.username()).orElse(null);
    requireNotLocked(user);

    Authentication authentication;
    try {
      authentication = authenticationManager.authenticate(
          new UsernamePasswordAuthenticationToken(request.username(), request.password()));
    } catch (AuthenticationException ex) {
      if (user != null) {
        registerFailedAttempt(user);
      }
      throw ex;
    }
    clearFailedAttempts(user);

    if (user != null && user.isMfaEnabled()) {
      String mfaToken = jwtService.generateMfaChallengeToken(authentication.getName());
      return LoginResponse.mfaRequired(mfaToken, jwtService.getMfaChallengeExpirySeconds());
    }

    List<String> authorities = authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .toList();
    return LoginResponse.authenticated(
        issueFullToken(user, authorities, authentication.getName(), "/api/v1/auth/login"));
  }

  /** Step 2 of an MFA login: exchange the challenge token + a valid TOTP code for a real JWT. */
  @Transactional(noRollbackFor = AuthenticationException.class)
  public TokenResponse verifyMfa(MfaVerifyRequest request) {
    Claims claims;
    try {
      claims = jwtService.parse(request.mfaToken());
    } catch (JwtException | IllegalArgumentException ex) {
      throw new BadCredentialsException("Session MFA invalide ou expirée.");
    }
    if (!jwtService.isMfaChallenge(claims)) {
      throw new BadCredentialsException("Jeton MFA invalide.");
    }

    String username = claims.getSubject();
    User user = users.findByUsername(username).orElse(null);
    if (user == null || !user.isMfaEnabled()) {
      throw new BadCredentialsException("Compte introuvable ou double authentification désactivée.");
    }
    requireNotLocked(user);

    if (!mfaService.verifyCode(user, request.code())) {
      registerFailedAttempt(user);
      throw new BadCredentialsException("Code de vérification invalide.");
    }
    clearFailedAttempts(user);

    List<String> authorities = NavigationUserDetailsService.authorities(user).stream()
        .map(GrantedAuthority::getAuthority)
        .toList();
    return issueFullToken(user, authorities, username, MFA_VERIFY_PATH);
  }

  private TokenResponse issueFullToken(User user, List<String> authorities, String username,
      String auditPath) {
    UserSession session = sessionService.create(user, Duration.ofSeconds(jwtService.getExpirySeconds()));
    String token = jwtService.generateToken(username, authorities, session.getId());
    auditService.recordLogin(username, auditPath);
    return new TokenResponse(token, "Bearer", jwtService.getExpirySeconds(), summary(user, authorities));
  }

  private void requireNotLocked(User user) {
    if (user != null && user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
      throw new LockedException(
          "Compte temporairement verrouillé suite à plusieurs échecs de connexion. Réessayez plus tard.");
    }
  }

  private void clearFailedAttempts(User user) {
    if (user != null && (user.getFailedLoginAttempts() > 0 || user.getLockedUntil() != null)) {
      user.setFailedLoginAttempts(0);
      user.setLockedUntil(null);
      users.save(user);
    }
  }

  private void registerFailedAttempt(User user) {
    user.setFailedLoginAttempts(user.getFailedLoginAttempts() + 1);
    if (user.getFailedLoginAttempts() >= MAX_FAILED_ATTEMPTS) {
      user.setLockedUntil(Instant.now().plus(LOCKOUT_DURATION));
    }
    users.save(user);
  }

  /** Profile of the currently authenticated user. */
  @Transactional(readOnly = true)
  public UserSummary me(String username) {
    User user = users.findByUsername(username).orElseThrow();
    List<String> authorities = NavigationUserDetailsService.authorities(user).stream()
        .map(GrantedAuthority::getAuthority)
        .toList();
    return summary(user, authorities);
  }

  private UserSummary summary(User user, List<String> authorities) {
    List<String> roles = user.getRoles().stream().map(Role::getCode).sorted().toList();
    List<String> permissions = authorities.stream()
        .filter(a -> !a.startsWith("ROLE_"))
        .sorted()
        .toList();
    return new UserSummary(user.getUsername(), user.getEmail(), roles, permissions);
  }
}
