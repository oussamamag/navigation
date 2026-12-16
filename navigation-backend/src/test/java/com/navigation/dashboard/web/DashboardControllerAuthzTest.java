package com.navigation.dashboard.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.dashboard.service.DashboardService;
import com.navigation.dashboard.web.DashboardDtos.DashboardSummary;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gate on {@link DashboardController} with the real
 * {@link NavigationPermissionEvaluator} — no web/DB context. Confirms SPEC §8: the consolidated summary
 * requires {@code STATISTICS:READ}; a principal without it is denied (403), while the per-KPI gating
 * inside the payload is covered by {@code DashboardServiceImplTest}.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = DashboardControllerAuthzTest.TestConfig.class)
class DashboardControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    DashboardService dashboardService() {
      return mock(DashboardService.class);
    }

    @Bean
    DashboardController dashboardController(DashboardService service) {
      return new DashboardController(service);
    }
  }

  @Autowired private DashboardController controller;
  @Autowired private DashboardService service;

  private static Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void summaryDeniedWithoutStatisticsRead() {
    assertThatThrownBy(() -> controller.summary(null, null, null, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "STATISTICS:READ")
  void summaryAllowedWithStatisticsRead() {
    DashboardSummary stub = mock(DashboardSummary.class);
    when(service.summary(any(), any(), any(), any())).thenReturn(stub);
    assertThat(controller.summary(null, null, null, auth())).isSameAs(stub);
  }

  @Test
  @WithMockUser(authorities = "*")
  void summaryAllowedWithWildcard() {
    DashboardSummary stub = mock(DashboardSummary.class);
    when(service.summary(any(), any(), any(), any())).thenReturn(stub);
    assertThat(controller.summary(null, null, null, auth())).isSameAs(stub);
  }
}
