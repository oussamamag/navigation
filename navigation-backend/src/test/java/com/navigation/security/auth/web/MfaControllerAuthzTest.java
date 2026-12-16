package com.navigation.security.auth.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.security.auth.MfaService;
import com.navigation.security.auth.dto.MfaDtos.MfaConfirmRequest;
import com.navigation.security.auth.dto.MfaDtos.MfaDisableRequest;
import com.navigation.security.auth.dto.MfaDtos.MfaStatusResponse;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.security.Principal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * {@code @PreAuthorize} gate on {@link MfaController} — same lightweight pattern as the other
 * controller-authz tests in this codebase (real {@code MethodSecurityConfig}, nothing mocked
 * about the security evaluation itself). MFA enrollment is self-service
 * ({@code isAuthenticated()}, like {@code UserController#changeOwnPassword} — not RBAC-matrix
 * gated): any authenticated principal, regardless of role, may manage their own MFA; an
 * anonymous caller must not.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = MfaControllerAuthzTest.TestConfig.class)
class MfaControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    MfaService mfaService() {
      return mock(MfaService.class);
    }

    @Bean
    MfaController mfaController(MfaService service) {
      return new MfaController(service);
    }
  }

  @Autowired private MfaController controller;
  @Autowired private MfaService service;

  private static Principal principal(String name) {
    return () -> name;
  }

  @Test
  @WithAnonymousUser
  void statusDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.status(principal("alice")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(username = "alice")
  void statusAllowedForAnyAuthenticatedUser() {
    when(service.status("alice")).thenReturn(new MfaStatusResponse(true));
    assertThat(controller.status(principal("alice")).enabled()).isTrue();
  }

  @Test
  @WithAnonymousUser
  void setupDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.setup(principal("alice")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithAnonymousUser
  void confirmDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.confirm(principal("alice"), new MfaConfirmRequest("123456")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(username = "alice")
  void confirmAllowedForAnyAuthenticatedUser() {
    controller.confirm(principal("alice"), new MfaConfirmRequest("123456"));
    org.mockito.Mockito.verify(service).confirm("alice", "123456");
  }

  @Test
  @WithAnonymousUser
  void disableDeniedForAnonymousCaller() {
    assertThatThrownBy(() -> controller.disable(
        principal("alice"), new MfaDisableRequest("pw", "123456")))
        .isInstanceOf(AccessDeniedException.class);
  }
}
