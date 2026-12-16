package com.navigation.apron.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.apron.domain.ApronLog;
import com.navigation.apron.domain.ApronLogCategory;
import com.navigation.apron.domain.CoordinationAction;
import com.navigation.apron.domain.CoordinationStatus;
import com.navigation.apron.domain.CoordinationTarget;
import com.navigation.apron.repository.ApronLogRepository;
import com.navigation.apron.service.ApronCoordinationService;
import com.navigation.apron.web.ApronCoordinationDtos.RejectRequest;
import com.navigation.apron.web.ApronCoordinationDtos.RouteRequest;
import com.navigation.apron.web.ApronDtos.ApronLogPage;
import com.navigation.apron.web.ApronDtos.ApronLogResponse;
import com.navigation.security.rbac.ApronCoordinationAuthorizer;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
 * Verifies the {@code @PreAuthorize} gates on {@link ApronCoordinationController} with the real
 * {@link NavigationPermissionEvaluator} and {@link ApronCoordinationAuthorizer} — no web/DB
 * context, same approach as {@code DocumentValidationControllerAuthzTest}. Confirms SPEC §8.2:
 * routing needs {@code APRON:UPDATE}; acknowledging/resolving/rejecting needs both
 * {@code APRON:COORDINATE} <em>and</em> actually holding the role the entry was routed to (not
 * just any coordination-capable role), with an {@code APRON:ADMIN}/{@code *} override.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = ApronCoordinationControllerAuthzTest.TestConfig.class)
class ApronCoordinationControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    ApronLogRepository apronLogRepository() {
      return mock(ApronLogRepository.class);
    }

    @Bean("apronCoordinationAuthz")
    ApronCoordinationAuthorizer apronCoordinationAuthz(ApronLogRepository repo) {
      return new ApronCoordinationAuthorizer(repo);
    }

    @Bean
    ApronCoordinationService apronCoordinationService() {
      return mock(ApronCoordinationService.class);
    }

    @Bean
    ApronCoordinationController apronCoordinationController(ApronCoordinationService service) {
      return new ApronCoordinationController(service);
    }
  }

  @Autowired private ApronCoordinationController controller;
  @Autowired private ApronCoordinationService service;
  @Autowired private ApronLogRepository logRepository;

  private final UUID logId = UUID.randomUUID();

  private ApronLogResponse ok(CoordinationStatus status) {
    return new ApronLogResponse(
        logId, ApronLogCategory.COORDINATION, null, "msg", null, "piste1", null,
        CoordinationTarget.AIS, status, null, "piste1", null, null, null, null);
  }

  private void routedToAis() {
    ApronLog entry = new ApronLog();
    entry.setId(logId);
    entry.setCoordinationTarget(CoordinationTarget.AIS);
    entry.setCoordinationStatus(CoordinationStatus.ROUTED);
    when(logRepository.findById(logId)).thenReturn(Optional.of(entry));
  }

  // --- route (APRON:UPDATE) ---------------------------------------------------

  @Test
  @WithMockUser(authorities = "APRON:READ")
  void routeDeniedWithoutApronUpdate() {
    assertThatThrownBy(() -> controller.route(logId, new RouteRequest(CoordinationTarget.AIS, null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "APRON:UPDATE")
  void routeAllowedWithApronUpdate() {
    when(service.route(eq(logId), eq(CoordinationTarget.AIS), any(), any()))
        .thenReturn(ok(CoordinationStatus.ROUTED));

    var result = controller.route(logId, new RouteRequest(CoordinationTarget.AIS, "note"), auth());

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.ROUTED);
  }

  // --- acknowledge/resolve/reject: role-match required ------------------------

  @Test
  @WithMockUser(authorities = {"APRON:COORDINATE", "ROLE_ATC"})
  void acknowledgeDeniedForCoordinationCapableRoleNotTheRoutedTarget() {
    routedToAis(); // routed to AIS, caller only holds ROLE_ATC

    assertThatThrownBy(() -> controller.acknowledge(logId, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ROLE_AIS")
  void acknowledgeDeniedWithoutApronCoordinatePermissionEvenIfRoleMatches() {
    // Defense in depth: holding the matching ROLE_AIS authority alone is not enough without the
    // coarse-grained APRON:COORDINATE permission.
    routedToAis();

    assertThatThrownBy(() -> controller.acknowledge(logId, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"APRON:COORDINATE", "ROLE_AIS"})
  void acknowledgeAllowedForTheRoutedToRole() {
    routedToAis();
    when(service.transition(eq(logId), eq(CoordinationAction.ACKNOWLEDGE), any(), any()))
        .thenReturn(ok(CoordinationStatus.ACKNOWLEDGED));

    var result = controller.acknowledge(logId, auth());

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.ACKNOWLEDGED);
  }

  @Test
  @WithMockUser(authorities = "*")
  void acknowledgeAllowedForAdminOverrideEvenWithoutMatchingRole() {
    routedToAis();
    when(service.transition(eq(logId), eq(CoordinationAction.ACKNOWLEDGE), any(), any()))
        .thenReturn(ok(CoordinationStatus.ACKNOWLEDGED));

    var result = controller.acknowledge(logId, auth());

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.ACKNOWLEDGED);
  }

  @Test
  @WithMockUser(authorities = {"APRON:COORDINATE", "ROLE_QUALITE"})
  void resolveDeniedWhenRoutedToADifferentService() {
    routedToAis(); // routed to AIS, caller holds ROLE_QUALITE

    assertThatThrownBy(() -> controller.resolve(logId, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"APRON:COORDINATE", "ROLE_AIS"})
  void rejectAllowedForTheRoutedToRole() {
    routedToAis();
    when(service.transition(eq(logId), eq(CoordinationAction.REJECT), eq("hors périmètre"), any()))
        .thenReturn(ok(CoordinationStatus.REJECTED));

    var result = controller.reject(logId, new RejectRequest("hors périmètre"), auth());

    assertThat(result.coordinationStatus()).isEqualTo(CoordinationStatus.REJECTED);
  }

  // --- inbox (APRON:COORDINATE) -----------------------------------------------

  @Test
  @WithMockUser(authorities = "APRON:READ")
  void inboxDeniedWithoutApronCoordinate() {
    assertThatThrownBy(() -> controller.inbox(null, 0, 50, auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = {"APRON:COORDINATE", "ROLE_AIS"})
  void inboxAllowedWithApronCoordinate() {
    when(service.inbox(any(), any(), eq(0), eq(50)))
        .thenReturn(new ApronLogPage(List.of(), 0, 0, 50));

    var page = controller.inbox(null, 0, 50, auth());

    assertThat(page.total()).isZero();
  }

  private static Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }
}
