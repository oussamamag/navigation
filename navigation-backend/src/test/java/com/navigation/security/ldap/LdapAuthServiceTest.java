package com.navigation.security.ldap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.audit.service.AuditService;
import com.navigation.identity.domain.Permission;
import com.navigation.identity.domain.Role;
import com.navigation.identity.domain.User;
import com.navigation.security.auth.dto.LoginRequest;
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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.server.ResponseStatusException;

/**
 * LDAP login orchestration (Phase 3E). Confirms the feature flag guards the path (503 when off),
 * that a rejected bind is a 401, and that a successful bind provisions the user, issues a Navigation JWT
 * carrying the mapped authorities, and audits the resolved username.
 */
@ExtendWith(MockitoExtension.class)
class LdapAuthServiceTest {

  @Mock private ObjectProvider<LdapDirectory> directoryProvider;
  @Mock private LdapDirectory directory;
  @Mock private LdapUserProvisioner provisioner;
  @Mock private AuditService auditService;
  @Mock private SessionService sessionService;

  private final JwtService jwtService = new JwtService(
      "dev-only-change-me-please-32byte-minimum-secret-value", 3600, "navigation", 300);
  private LdapProperties props;
  private LdapAuthService service;

  @BeforeEach
  void setUp() {
    props = new LdapProperties();
    service = new LdapAuthService(
        directoryProvider, provisioner, jwtService, auditService, props, sessionService);
  }

  private static User user() {
    Permission perm = new Permission();
    perm.setCode("FLIGHTS:READ");
    Role role = new Role();
    role.setCode("ATC");
    role.setName("ATC");
    role.getPermissions().add(perm);
    User user = new User();
    user.setUsername("jdoe");
    user.setEmail("jdoe@corp.mil");
    user.getRoles().add(role);
    return user;
  }

  @Test
  void disabledFlagYields503() {
    props.setEnabled(false);
    assertThatThrownBy(() -> service.login(new LoginRequest("jdoe", "pw")))
        .isInstanceOf(ResponseStatusException.class)
        .hasMessageContaining("503");
  }

  @Test
  void rejectedBindYields401() {
    props.setEnabled(true);
    when(directoryProvider.getIfAvailable()).thenReturn(directory);
    when(directory.authenticate("jdoe", "bad")).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.login(new LoginRequest("jdoe", "bad")))
        .isInstanceOf(BadCredentialsException.class);
  }

  @Test
  void successProvisionsIssuesTokenAndAudits() {
    props.setEnabled(true);
    when(directoryProvider.getIfAvailable()).thenReturn(directory);
    when(directory.authenticate("jdoe", "pw"))
        .thenReturn(Optional.of(new LdapUser("jdoe", "jdoe@corp.mil", "John Doe", Set.of("atc"))));
    when(provisioner.provision(any())).thenReturn(user());
    UserSession session = new UserSession();
    session.setId(UUID.randomUUID());
    when(sessionService.create(any(), any(Duration.class))).thenReturn(session);

    TokenResponse res = service.login(new LoginRequest("jdoe", "pw"));

    assertThat(res.accessToken()).isNotBlank();
    assertThat(res.user().username()).isEqualTo("jdoe");
    assertThat(res.user().permissions()).contains("FLIGHTS:READ");
    assertThat(res.user().roles()).contains("ATC");
    verify(auditService).record(eq("jdoe"), eq("LOGIN_LDAP"), eq("POST"), any(), eq(200), any());
  }
}
