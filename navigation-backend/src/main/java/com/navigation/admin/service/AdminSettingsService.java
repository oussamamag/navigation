package com.navigation.admin.service;

import com.navigation.admin.domain.AlertSettings;
import com.navigation.admin.domain.AnomalyDetectionSettings;
import com.navigation.admin.domain.WebhookSettings;
import com.navigation.admin.repository.AlertSettingsRepository;
import com.navigation.admin.repository.AnomalyDetectionSettingsRepository;
import com.navigation.admin.repository.WebhookSettingsRepository;
import com.navigation.admin.web.AdminDtos.AlertSettingsResponse;
import com.navigation.admin.web.AdminDtos.AnomalySettingsResponse;
import com.navigation.admin.web.AdminDtos.UpdateAlertSettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateAnomalySettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateWebhookSettingsRequest;
import com.navigation.admin.web.AdminDtos.WebhookSettingsResponse;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.DiffBuilder;
import com.navigation.audit.service.FieldChange;
import com.navigation.common.exception.BadRequestException;
import com.navigation.security.crypto.WebhookSecretCipher;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Admin-editable alert and statistical-anomaly thresholds (SPEC §3.11/§9.3 "configuration des
 * alertes" + "gestion des seuils statistiques").
 *
 * <p>Each settings table is a single row, seeded once by Liquibase with the values that used to
 * be hardcoded in {@code application.yml}. {@link com.navigation.alerts.service.AlertGenerator}
 * and {@link com.navigation.anomalies.service.AnomalyDetector} read the row directly (not through
 * this service, to avoid a web-layer DTO dependency from those modules) at the start of every
 * scheduled scan, so a change here takes effect on the next run without a restart.
 */
@Service
@RequiredArgsConstructor
public class AdminSettingsService {

  private final AlertSettingsRepository alertSettings;
  private final AnomalyDetectionSettingsRepository anomalySettings;
  private final WebhookSettingsRepository webhookSettings;
  private final WebhookSecretCipher webhookSecretCipher;
  private final AuditChangeTracker changeTracker;

  @Transactional(readOnly = true)
  public AlertSettingsResponse getAlertSettings() {
    return toResponse(requireAlertSettings());
  }

  @Transactional
  public AlertSettingsResponse updateAlertSettings(UpdateAlertSettingsRequest req) {
    AlertSettings settings = requireAlertSettings();
    // Before/after diff for the audit trail (SPEC §9.4) — these thresholds drive alert generation
    // platform-wide, so knowing exactly which value changed (not just "someone updated settings")
    // matters for traceability.
    List<FieldChange> changes = new DiffBuilder()
        .diff("certificationsExpiryWarningDays", settings.getCertificationsExpiryWarningDays(),
            req.certificationsExpiryWarningDays())
        .diff("aisExpiryWarningDays", settings.getAisExpiryWarningDays(),
            req.aisExpiryWarningDays())
        .diff("medicalVisitDueWarningDays", settings.getMedicalVisitDueWarningDays(),
            req.medicalVisitDueWarningDays())
        .diff("documentRetentionDays", settings.getDocumentRetentionDays(),
            req.documentRetentionDays())
        .build();
    settings.setCertificationsExpiryWarningDays(req.certificationsExpiryWarningDays());
    settings.setAisExpiryWarningDays(req.aisExpiryWarningDays());
    settings.setMedicalVisitDueWarningDays(req.medicalVisitDueWarningDays());
    settings.setDocumentRetentionDays(req.documentRetentionDays());
    AlertSettingsResponse response = toResponse(alertSettings.save(settings));
    changeTracker.stage(changes);
    return response;
  }

  @Transactional(readOnly = true)
  public AnomalySettingsResponse getAnomalySettings() {
    return toResponse(requireAnomalySettings());
  }

  @Transactional
  public AnomalySettingsResponse updateAnomalySettings(UpdateAnomalySettingsRequest req) {
    AnomalyDetectionSettings settings = requireAnomalySettings();
    List<FieldChange> changes = new DiffBuilder()
        .diff("lookbackDays", settings.getLookbackDays(), req.lookbackDays())
        .diff("outlierSigma", settings.getOutlierSigma(), req.outlierSigma())
        .diff("minDelayMinutes", settings.getMinDelayMinutes(), req.minDelayMinutes())
        .build();
    settings.setLookbackDays(req.lookbackDays());
    settings.setOutlierSigma(req.outlierSigma());
    settings.setMinDelayMinutes(req.minDelayMinutes());
    AnomalySettingsResponse response = toResponse(anomalySettings.save(settings));
    changeTracker.stage(changes);
    return response;
  }

  @Transactional(readOnly = true)
  public WebhookSettingsResponse getWebhookSettings() {
    return toResponse(requireWebhookSettings());
  }

  /**
   * Updates the outbound webhook (cahier des charges §9.5). {@code secret} is write-only: a
   * blank/omitted value leaves the previously stored secret untouched; a non-blank value replaces
   * it (re-encrypted, never logged, never echoed back). The audit diff records only whether the
   * secret changed, never its value (SPEC §9.4 before/after trail must not leak secrets).
   */
  @Transactional
  public WebhookSettingsResponse updateWebhookSettings(UpdateWebhookSettingsRequest req) {
    WebhookSettings settings = requireWebhookSettings();
    String targetUrl = blankToNull(req.targetUrl());
    if (req.enabled() && !StringUtils.hasText(targetUrl)) {
      throw new BadRequestException("targetUrl is required to enable the webhook");
    }
    if (targetUrl != null) {
      requireHttpsUrl(targetUrl);
    }
    boolean secretProvided = StringUtils.hasText(req.secret());
    if (secretProvided && req.secret().trim().length() < 16) {
      throw new BadRequestException("secret must be at least 16 characters");
    }

    List<FieldChange> changes = new DiffBuilder()
        .diff("enabled", settings.isEnabled(), req.enabled())
        .diff("targetUrl", settings.getTargetUrl(), targetUrl)
        .diff("secretConfigured", settings.getSecretEncrypted() != null,
            secretProvided || settings.getSecretEncrypted() != null)
        .build();

    settings.setEnabled(req.enabled());
    settings.setTargetUrl(targetUrl);
    if (secretProvided) {
      if (!webhookSecretCipher.isConfigured()) {
        throw new BadRequestException(
            "Webhook secret storage is not configured on this server "
                + "(NAVIGATION_WEBHOOK_ENCRYPTION_KEY)");
      }
      settings.setSecretEncrypted(webhookSecretCipher.encrypt(req.secret().trim()));
    }
    WebhookSettingsResponse response = toResponse(webhookSettings.save(settings));
    changeTracker.stage(changes);
    return response;
  }

  private static void requireHttpsUrl(String targetUrl) {
    URI uri;
    try {
      uri = URI.create(targetUrl);
    } catch (IllegalArgumentException e) {
      throw new BadRequestException("targetUrl is not a valid URI");
    }
    if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
        || uri.getRawUserInfo() != null) {
      throw new BadRequestException(
          "targetUrl must be an absolute https URL without embedded credentials");
    }
  }

  private static String blankToNull(String s) {
    return StringUtils.hasText(s) ? s.trim() : null;
  }

  private WebhookSettings requireWebhookSettings() {
    // Liquibase 0033-webhook-settings always seeds exactly one disabled row.
    return webhookSettings.findFirstByOrderByCreatedAtAsc()
        .orElseThrow(() -> new IllegalStateException(
            "webhook_settings row missing — check Liquibase changeset 0033-webhook-settings"));
  }

  private static WebhookSettingsResponse toResponse(WebhookSettings s) {
    return new WebhookSettingsResponse(
        s.isEnabled(), s.getTargetUrl(), s.getSecretEncrypted() != null);
  }

  private AlertSettings requireAlertSettings() {
    // Liquibase 0025-alert-settings always seeds exactly one row; this would only be empty on a
    // database that skipped that migration.
    return alertSettings.findFirstByOrderByCreatedAtAsc()
        .orElseThrow(() -> new IllegalStateException(
            "alert_settings row missing — check Liquibase changeset 0025-alert-settings"));
  }

  private AnomalyDetectionSettings requireAnomalySettings() {
    return anomalySettings.findFirstByOrderByCreatedAtAsc()
        .orElseThrow(() -> new IllegalStateException(
            "anomaly_detection_settings row missing — check Liquibase changeset "
                + "0025-anomaly-detection-settings"));
  }

  private static AlertSettingsResponse toResponse(AlertSettings s) {
    return new AlertSettingsResponse(
        s.getCertificationsExpiryWarningDays(), s.getAisExpiryWarningDays(),
        s.getMedicalVisitDueWarningDays(), s.getDocumentRetentionDays());
  }

  private static AnomalySettingsResponse toResponse(AnomalyDetectionSettings s) {
    return new AnomalySettingsResponse(
        s.getLookbackDays(), s.getOutlierSigma(), s.getMinDelayMinutes());
  }
}
