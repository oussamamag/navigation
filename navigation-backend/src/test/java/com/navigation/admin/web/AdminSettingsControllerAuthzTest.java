package com.navigation.admin.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.navigation.admin.service.AdminSettingsService;
import com.navigation.admin.web.AdminDtos.AlertSettingsResponse;
import com.navigation.admin.web.AdminDtos.AnomalySettingsResponse;
import com.navigation.admin.web.AdminDtos.UpdateAlertSettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateAnomalySettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateWebhookSettingsRequest;
import com.navigation.admin.web.AdminDtos.WebhookSettingsResponse;
import com.navigation.security.rbac.MethodSecurityConfig;
import com.navigation.security.rbac.NavigationPermissionEvaluator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Verifies the {@code @PreAuthorize} gates on {@link AdminSettingsController} — same lightweight
 * pattern as the other controller-authz tests in this codebase. Alert and anomaly-detection
 * threshold settings (SPEC §3.11/§9.3) are ADMIN-only: a SUPERVISEUR/QUALITE principal who can
 * read/review alerts and anomalies elsewhere must NOT be able to read or change the thresholds
 * that drive them.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = AdminSettingsControllerAuthzTest.TestConfig.class)
class AdminSettingsControllerAuthzTest {

  @Configuration
  @Import(MethodSecurityConfig.class)
  static class TestConfig {
    @Bean
    NavigationPermissionEvaluator permissionEvaluator() {
      return new NavigationPermissionEvaluator();
    }

    @Bean
    AdminSettingsService adminSettingsService() {
      return mock(AdminSettingsService.class);
    }

    @Bean
    AdminSettingsController adminSettingsController(AdminSettingsService service) {
      return new AdminSettingsController(service);
    }
  }

  @Autowired private AdminSettingsController controller;
  @Autowired private AdminSettingsService service;

  @Test
  @WithMockUser(authorities = {"ALERTS:READ", "ALERTS:MANAGE"})
  void getAlertSettingsDeniedWithOnlyAlertsPermissions() {
    assertThatThrownBy(controller::getAlertSettings).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void getAlertSettingsAllowedWithAdminRead() {
    when(service.getAlertSettings()).thenReturn(new AlertSettingsResponse(30, 30, 30, 1095));
    assertThat(controller.getAlertSettings().certificationsExpiryWarningDays()).isEqualTo(30);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void updateAlertSettingsDeniedWithOnlyAdminRead() {
    assertThatThrownBy(
        () -> controller.updateAlertSettings(new UpdateAlertSettingsRequest(10, 10, 10, 365)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:UPDATE")
  void updateAlertSettingsAllowedWithAdminUpdate() {
    when(service.updateAlertSettings(any())).thenReturn(new AlertSettingsResponse(10, 10, 10, 365));
    assertThat(controller.updateAlertSettings(new UpdateAlertSettingsRequest(10, 10, 10, 365))
        .medicalVisitDueWarningDays()).isEqualTo(10);
  }

  @Test
  @WithMockUser(authorities = {"ANOMALIES:READ", "ANOMALIES:REVIEW"})
  void getAnomalySettingsDeniedWithOnlyAnomaliesPermissions() {
    assertThatThrownBy(controller::getAnomalySettings).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void getAnomalySettingsAllowedWithAdminRead() {
    when(service.getAnomalySettings()).thenReturn(new AnomalySettingsResponse(30, 3.0, 60));
    assertThat(controller.getAnomalySettings().outlierSigma()).isEqualTo(3.0);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void updateAnomalySettingsDeniedWithOnlyAdminRead() {
    assertThatThrownBy(
        () -> controller.updateAnomalySettings(new UpdateAnomalySettingsRequest(10, 2.0, 30)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:UPDATE")
  void updateAnomalySettingsAllowedWithAdminUpdate() {
    when(service.updateAnomalySettings(any())).thenReturn(new AnomalySettingsResponse(10, 2.0, 30));
    assertThat(controller.updateAnomalySettings(new UpdateAnomalySettingsRequest(10, 2.0, 30))
        .lookbackDays()).isEqualTo(10);
  }

  @Test
  @WithMockUser(authorities = {"ALERTS:READ", "ALERTS:MANAGE"})
  void getWebhookSettingsDeniedWithoutAdminRead() {
    assertThatThrownBy(controller::getWebhookSettings).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void getWebhookSettingsAllowedWithAdminRead() {
    when(service.getWebhookSettings()).thenReturn(
        new WebhookSettingsResponse(true, "https://partner.example.com/hook", true));
    assertThat(controller.getWebhookSettings().enabled()).isTrue();
  }

  @Test
  @WithMockUser(authorities = "ADMIN:READ")
  void updateWebhookSettingsDeniedWithOnlyAdminRead() {
    assertThatThrownBy(() -> controller.updateWebhookSettings(
        new UpdateWebhookSettingsRequest(true, "https://partner.example.com/hook", null)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @WithMockUser(authorities = "ADMIN:UPDATE")
  void updateWebhookSettingsAllowedWithAdminUpdate() {
    when(service.updateWebhookSettings(any())).thenReturn(
        new WebhookSettingsResponse(true, "https://partner.example.com/hook", false));
    assertThat(controller.updateWebhookSettings(
        new UpdateWebhookSettingsRequest(true, "https://partner.example.com/hook", null))
        .enabled()).isTrue();
  }
}
