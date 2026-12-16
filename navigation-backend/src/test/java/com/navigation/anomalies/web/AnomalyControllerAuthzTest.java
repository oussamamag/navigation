package com.navigation.anomalies.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.anomalies.domain.AnomalyReviewStatus;
import com.navigation.anomalies.service.AnomalyService;
import com.navigation.anomalies.web.AnomalyDtos.AnomalyPage;
import com.navigation.anomalies.web.AnomalyDtos.DismissRequest;
import com.navigation.anomalies.web.AnomalyDtos.ReviewNotice;
import com.navigation.anomalies.web.AnomalyDtos.ReviewRequest;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import java.util.List;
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
 * Verifies the {@code @PreAuthorize} gates on {@link AnomalyController} with the real
 * {@link NavigationPermissionEvaluator} — no web/DB context. Confirms SPEC §8: reads need
 * {@code ANOMALIES:READ} (broad), while the human-review actions (confirm/dismiss/refresh) need
 * {@code ANOMALIES:REVIEW} — a read-only principal cannot review.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AnomalyControllerAuthzTest.TestConfig.class)
class AnomalyControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AnomalyService anomalyService() {
      return mock(AnomalyService.class);
    }

    @Bean
    AnomalyController anomalyController(AnomalyService service) {
      return new AnomalyController(service);
    }
  }

  @Autowired private AnomalyController controller;
  @Autowired private AnomalyService service;

  private static Authentication auth() {
    return SecurityContextHolder.getContext().getAuthentication();
  }

  // --- reads: require ANOMALIES:READ ---------------------------------------

  @Test
  @WithMockUser(authorities = "FLIGHTS:READ")
  void listDeniedWithoutAnomaliesRead() {
    assertThatThrownBy(() -> controller.list(null, 0, 50))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ANOMALIES:READ")
  void listAllowedWithAnomaliesRead() {
    when(service.list(any(), eq(0), eq(50)))
        .thenReturn(new AnomalyPage(List.of(), 0, 0, 50, ReviewNotice.standard()));
    assertThat(controller.list(null, 0, 50).notice().humanReviewRequired()).isTrue();
  }

  // --- review actions: require ANOMALIES:REVIEW ----------------------------

  @Test
  @WithMockUser(authorities = "ANOMALIES:READ")
  void confirmDeniedWithOnlyReadPermission() {
    assertThatThrownBy(() -> controller.confirm(UUID.randomUUID(), new ReviewRequest(null), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ANOMALIES:READ")
  void dismissDeniedWithOnlyReadPermission() {
    assertThatThrownBy(
        () -> controller.dismiss(UUID.randomUUID(), new DismissRequest("bruit"), auth()))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ANOMALIES:READ")
  void refreshDeniedWithOnlyReadPermission() {
    assertThatThrownBy(() -> controller.refresh()).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ANOMALIES:REVIEW")
  void confirmAllowedWithReviewPermission() {
    UUID id = UUID.randomUUID();
    when(service.confirm(eq(id), any(), any())).thenReturn(null);
    // No exception thrown == authorized; the service itself is mocked.
    controller.confirm(id, new ReviewRequest("vrai positif"), auth());
  }

  @Test
  @WithMockUser(authorities = "ANOMALIES:REVIEW")
  void refreshAllowedWithReviewPermission() {
    when(service.refresh()).thenReturn(0);
    assertThat(controller.refresh()).containsEntry("created", 0);
  }

  // --- filtered reads still gated on READ ----------------------------------

  @Test
  @WithMockUser(authorities = "ANOMALIES:READ")
  void filteredListAllowedWithAnomaliesRead() {
    when(service.list(eq(AnomalyReviewStatus.NEW), eq(0), eq(50)))
        .thenReturn(new AnomalyPage(List.of(), 0, 0, 50, ReviewNotice.standard()));
    assertThat(controller.list(AnomalyReviewStatus.NEW, 0, 50).content()).isEmpty();
  }
}
