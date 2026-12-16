package com.navigation.admin.web;

import com.navigation.admin.service.AdminSettingsService;
import com.navigation.admin.web.AdminDtos.AlertSettingsResponse;
import com.navigation.admin.web.AdminDtos.AnomalySettingsResponse;
import com.navigation.admin.web.AdminDtos.UpdateAlertSettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateAnomalySettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateWebhookSettingsRequest;
import com.navigation.admin.web.AdminDtos.WebhookSettingsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administration — alert and statistical anomaly-detection threshold settings (SPEC §3.11/§9.3
 * "configuration des alertes" + "gestion des seuils statistiques").
 *
 * <p>Both groups of thresholds were previously hardcoded in {@code application.yml}
 * ({@code navigation.certifications/ais/medical-visits.*-warning-days} and
 * {@code navigation.anomalies.lookback-days/outlier-sigma/min-delay-minutes}). They now live in
 * DB-backed single-row settings tables that {@code AlertGenerator}/{@code AnomalyDetector} read
 * on every scheduled scan; the YAML values remain only as the seed/fallback defaults.
 *
 * <p><b>RBAC (SPEC §8/§9.3).</b> ADMIN-only: {@code ADMIN:READ} to view, {@code ADMIN:UPDATE} to
 * change. No other role holds these permissions.
 */
@Tag(name = "Admin")
@RestController
@RequestMapping("/api/v1/admin/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

  private final AdminSettingsService service;

  @Operation(summary = "Get the current alert threshold settings")
  @GetMapping("/alerts")
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public AlertSettingsResponse getAlertSettings() {
    return service.getAlertSettings();
  }

  @Operation(summary = "Update the alert threshold settings")
  @PutMapping("/alerts")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public AlertSettingsResponse updateAlertSettings(
      @Valid @RequestBody UpdateAlertSettingsRequest req) {
    return service.updateAlertSettings(req);
  }

  @Operation(summary = "Get the current statistical anomaly-detection threshold settings")
  @GetMapping("/anomaly-detection")
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public AnomalySettingsResponse getAnomalySettings() {
    return service.getAnomalySettings();
  }

  @Operation(summary = "Update the statistical anomaly-detection threshold settings")
  @PutMapping("/anomaly-detection")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public AnomalySettingsResponse updateAnomalySettings(
      @Valid @RequestBody UpdateAnomalySettingsRequest req) {
    return service.updateAnomalySettings(req);
  }

  @Operation(summary = "Get the outbound webhook configuration (secret never returned)")
  @GetMapping("/webhook")
  @PreAuthorize("hasPermission('ADMIN','READ')")
  public WebhookSettingsResponse getWebhookSettings() {
    return service.getWebhookSettings();
  }

  @Operation(summary = "Update the outbound webhook (blank secret keeps the previous one)")
  @PutMapping("/webhook")
  @PreAuthorize("hasPermission('ADMIN','UPDATE')")
  public WebhookSettingsResponse updateWebhookSettings(
      @Valid @RequestBody UpdateWebhookSettingsRequest req) {
    return service.updateWebhookSettings(req);
  }
}
