package com.navigation.security.session.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.navigation.security.jwt.JwtAuthenticationFilter;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import com.navigation.security.session.SessionService;
import com.navigation.security.session.web.SessionDtos.SessionResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * {@code @PreAuthorize} gate on {@link SessionController} — same pattern as the other
 * controller-authz tests. Self-service ({@code isAuthenticated()}, not RBAC-matrix gated): any
 * authenticated user may list/revoke their own sessions; an anonymous caller must not.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = SessionControllerAuthzTest.TestConfig.class)
class SessionControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    SessionService sessionService() {
      return mock(SessionService.class);
    }

    @Bean
    SessionController sessionController(SessionService service) {
      return new SessionController(service);
    }
  }

  @Autowired private SessionController controller;
  @Autowired private SessionService service;

  private static Principal principal(String name) {
    return () -> name;
  }

  private static HttpServletRequest requestWithSessionId(UUID sid) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (sid != null) {
      request.setAttribute(JwtAuthenticationFilter.SESSION_ID_ATTRIBUTE, sid.toString());
    }
    return request;
  }

  @Test
  @WithAnonymousUser
  void listDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.list(principal("alice"), requestWithSessionId(null)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(username = "alice")
  void listAllowedForAnyAuthenticatedUserAndFlagsTheCurrentSession() {
    UUID current = UUID.randomUUID();
    when(service.listActive("alice", current)).thenReturn(List.of(
        new SessionResponse(current, "Windows — Chrome", "10.0.0.1", Instant.now(), Instant.now(),
            Instant.now().plusSeconds(3600), true)));

    List<SessionResponse> result = controller.list(principal("alice"), requestWithSessionId(current));

    assertThat(result).hasSize(1);
    assertThat(result.get(0).current()).isTrue();
  }

  @Test
  @WithAnonymousUser
  void revokeOneDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.revoke(principal("alice"), UUID.randomUUID()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(username = "alice")
  void revokeOneAllowedForAnyAuthenticatedUser() {
    UUID id = UUID.randomUUID();
    controller.revoke(principal("alice"), id);
    verify(service).revoke("alice", id);
  }

  @Test
  @WithAnonymousUser
  void revokeAllOthersDeniedForAnonymousCaller() {
    assertThatThrownBy(
        () -> controller.revokeAllOthers(principal("alice"), requestWithSessionId(null)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(username = "alice")
  void revokeAllOthersAllowedForAnyAuthenticatedUser() {
    UUID current = UUID.randomUUID();
    controller.revokeAllOthers(principal("alice"), requestWithSessionId(current));
    verify(service).revokeAllExceptCurrent("alice", current);
  }
}
