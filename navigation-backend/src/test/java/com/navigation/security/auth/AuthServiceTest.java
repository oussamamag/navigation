package com.navigation.security.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.audit.service.AuditService;
import com.navigation.identity.domain.Permission;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.identity.repository.UserRepository;
import com.navigation.security.auth.dto.LoginRequest;
import com.navigation.security.auth.dto.LoginResponse;
import com.navigation.security.auth.dto.MfaVerifyRequest;
import com.navigation.security.auth.dto.TokenResponse;
import com.navigation.security.jwt.JwtService;
import com.navigation.security.session.SessionService;
import com.navigation.security.session.domain.UserSession;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Covers the two-step MFA login (SPEC §9.1): a non-MFA account authenticates in one step as
 * before; an MFA-enabled account gets a challenge token first and only a verified 6-digit TOTP
 * code converts it into a real JWT (and creates the session row).
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

  @Mock private AuthenticationManager authenticationManager;
  @Mock private UserRepository users;
  @Mock private AuditService auditService;
  @Mock private SessionService sessionService;
  @Mock private MfaService mfaService;

  private final JwtService jwtService = new JwtService(
      "unit-test-secret-that-is-long-enough-32bytes+", 3600, "navigation", 300);

  private AuthService authService;

  @BeforeEach
  void setUp() {
    authService = new AuthService(
        authenticationManager, jwtService, users, auditService, sessionService, mfaService);
  }

  private static User user(String username, boolean mfaEnabled) {
    Permission perm = new Permission();
    perm.setCode("FLIGHTS:READ");
    Role role = new Role();
    role.setCode("ATC");
    role.setName("ATC");
    role.getPermissions().add(perm);
    User user = new User();
    user.setUsername(username);
    user.setEmail(username + "@navigation.local");
    user.setPasswordHash("bcrypt-hash");
    user.setMfaEnabled(mfaEnabled);
    user.getRoles().add(role);
    return user;
  }

  private UserSession newSession() {
    UserSession session = new UserSession();
    session.setId(UUID.randomUUID());
    return session;
  }

  @Test
  void loginWithoutMfaIssuesTokenDirectlyAndCreatesSession() {
    User user = user("alice", false);
    when(users.findByUsername("alice")).thenReturn(Optional.of(user));
    when(authenticationManager.authenticate(any())).thenReturn(
        new UsernamePasswordAuthenticationToken(
            "alice", null, Set.of(new SimpleGrantedAuthority("FLIGHTS:READ"))));
    when(sessionService.create(eq(user), any(Duration.class))).thenReturn(newSession());

    LoginResponse response = authService.login(new LoginRequest("alice", "pw"));

    assertThat(response.status()).isEqualTo(LoginResponse.Status.AUTHENTICATED);
    assertThat(response.token().accessToken()).isNotBlank();
    assertThat(response.mfaChallenge()).isNull();
    verify(auditService).recordLogin("alice", "/api/v1/auth/login");
  }

  @Test
  void loginWithMfaEnabledReturnsChallengeInsteadOfToken() {
    User user = user("bob", true);
    when(users.findByUsername("bob")).thenReturn(Optional.of(user));
    when(authenticationManager.authenticate(any())).thenReturn(
        new UsernamePasswordAuthenticationToken("bob", null, Set.of()));

    LoginResponse response = authService.login(new LoginRequest("bob", "pw"));

    assertThat(response.status()).isEqualTo(LoginResponse.Status.MFA_REQUIRED);
    assertThat(response.token()).isNull();
    assertThat(response.mfaChallenge().mfaToken()).isNotBlank();
    verify(sessionService, never()).create(any(), any());
    verify(auditService, never()).recordLogin(anyString(), anyString());
  }

  @Test
  void loginLocksAccountAfterRepeatedFailures() {
    User user = user("carol", false);
    user.setFailedLoginAttempts(4);
    when(users.findByUsername("carol")).thenReturn(Optional.of(user));
    when(authenticationManager.authenticate(any()))
        .thenThrow(new BadCredentialsException("bad"));

    assertThatThrownBy(() -> authService.login(new LoginRequest("carol", "wrong")))
        .isInstanceOf(BadCredentialsException.class);

    assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
    assertThat(user.getLockedUntil()).isNotNull();
  }

  @Test
  void verifyMfaWithValidCodeIssuesToken() {
    User user = user("dave", true);
    String challenge = jwtService.generateMfaChallengeToken("dave");
    when(users.findByUsername("dave")).thenReturn(Optional.of(user));
    when(mfaService.verifyCode(user, "123456")).thenReturn(true);
    when(sessionService.create(eq(user), any(Duration.class))).thenReturn(newSession());

    TokenResponse response = authService.verifyMfa(new MfaVerifyRequest(challenge, "123456"));

    assertThat(response.accessToken()).isNotBlank();
    assertThat(response.user().username()).isEqualTo("dave");
    verify(auditService).recordLogin("dave", "/api/v1/auth/mfa/verify");
  }

  @Test
  void verifyMfaWithInvalidCodeIsRejectedAndCountsAsFailedAttempt() {
    User user = user("erin", true);
    String challenge = jwtService.generateMfaChallengeToken("erin");
    when(users.findByUsername("erin")).thenReturn(Optional.of(user));
    when(mfaService.verifyCode(user, "000000")).thenReturn(false);

    assertThatThrownBy(() -> authService.verifyMfa(new MfaVerifyRequest(challenge, "000000")))
        .isInstanceOf(BadCredentialsException.class);

    assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
    verify(sessionService, never()).create(any(), any());
  }

  @Test
  void verifyMfaRejectsALockedAccountBeforeCheckingTheCode() {
    User user = user("frank", true);
    user.setLockedUntil(java.time.Instant.now().plusSeconds(60));
    String challenge = jwtService.generateMfaChallengeToken("frank");
    when(users.findByUsername("frank")).thenReturn(Optional.of(user));

    assertThatThrownBy(() -> authService.verifyMfa(new MfaVerifyRequest(challenge, "123456")))
        .isInstanceOf(LockedException.class);

    verify(mfaService, never()).verifyCode(any(), any());
  }

  @Test
  void verifyMfaRejectsAnOrdinaryAccessTokenUsedInPlaceOfAChallenge() {
    // A normal full JWT (e.g. stolen from a request) must never work as an MFA challenge token —
    // JwtAuthenticationFilter already won't accept a challenge token as a bearer credential; this
    // is the mirror check inside AuthService itself.
    String ordinaryToken = jwtService.generateToken("mallory", java.util.List.of("ADMIN:ADMIN"));

    assertThatThrownBy(() -> authService.verifyMfa(new MfaVerifyRequest(ordinaryToken, "123456")))
        .isInstanceOf(BadCredentialsException.class);
  }
}
