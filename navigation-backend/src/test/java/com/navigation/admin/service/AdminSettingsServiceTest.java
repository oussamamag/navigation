package com.navigation.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.navigation.admin.domain.AlertSettings;
import com.navigation.admin.domain.AnomalyDetectionSettings;
import com.navigation.admin.domain.WebhookSettings;
import com.navigation.admin.repository.AlertSettingsRepository;
import com.navigation.admin.repository.AnomalyDetectionSettingsRepository;
import com.navigation.admin.repository.WebhookSettingsRepository;
import com.navigation.admin.web.AdminDtos.UpdateAlertSettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateAnomalySettingsRequest;
import com.navigation.admin.web.AdminDtos.UpdateWebhookSettingsRequest;
import com.navigation.audit.service.AuditChangeTracker;
import com.navigation.audit.service.FieldChange;
import com.navigation.security.crypto.WebhookSecretCipher;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Covers the admin-configurable alert and statistical anomaly-detection thresholds that close the
 * "configuration des alertes" + "gestion des seuils statistiques" gaps (SPEC §3.11/§9.3), plus the
 * before/after audit diff staged on update (SPEC §9.4).
 */
@ExtendWith(MockitoExtension.class)
class AdminSettingsServiceTest {

  @Mock private AlertSettingsRepository alertSettings;
  @Mock private AnomalyDetectionSettingsRepository anomalySettings;
  @Mock private WebhookSettingsRepository webhookSettings;

  private AuditChangeTracker changeTracker;
  private WebhookSecretCipher cipher;
  private AdminSettingsService service;

  @BeforeEach
  void setUp() {
    changeTracker = new AuditChangeTracker();
    cipher = new WebhookSecretCipher("unit-test-webhook-encryption-key-32bytes-min!");
    service = new AdminSettingsService(
        alertSettings, anomalySettings, webhookSettings, cipher, changeTracker);
  }

  @Test
  void getAlertSettingsReturnsTheSeededRow() {
    AlertSettings row = new AlertSettings();
    row.setCertificationsExpiryWarningDays(30);
    row.setAisExpiryWarningDays(30);
    row.setMedicalVisitDueWarningDays(30);
    row.setDocumentRetentionDays(1095);
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    var res = service.getAlertSettings();

    assertThat(res.certificationsExpiryWarningDays()).isEqualTo(30);
    assertThat(res.aisExpiryWarningDays()).isEqualTo(30);
    assertThat(res.medicalVisitDueWarningDays()).isEqualTo(30);
    assertThat(res.documentRetentionDays()).isEqualTo(1095);
  }

  @Test
  void updateAlertSettingsPersistsNewThresholds() {
    AlertSettings row = new AlertSettings();
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(alertSettings.save(row)).thenReturn(row);

    var res = service.updateAlertSettings(new UpdateAlertSettingsRequest(45, 15, 60, 730));

    assertThat(res.certificationsExpiryWarningDays()).isEqualTo(45);
    assertThat(res.aisExpiryWarningDays()).isEqualTo(15);
    assertThat(res.medicalVisitDueWarningDays()).isEqualTo(60);
    assertThat(res.documentRetentionDays()).isEqualTo(730);
    assertThat(row.getCertificationsExpiryWarningDays()).isEqualTo(45);

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field).containsExactlyInAnyOrder(
        "certificationsExpiryWarningDays", "aisExpiryWarningDays",
        "medicalVisitDueWarningDays", "documentRetentionDays");
  }

  @Test
  void updateAlertSettingsWithUnchangedValuesStagesNothing() {
    AlertSettings row = new AlertSettings();
    row.setCertificationsExpiryWarningDays(30);
    row.setAisExpiryWarningDays(30);
    row.setMedicalVisitDueWarningDays(30);
    row.setDocumentRetentionDays(1095);
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(alertSettings.save(row)).thenReturn(row);

    service.updateAlertSettings(new UpdateAlertSettingsRequest(30, 30, 30, 1095));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void getAlertSettingsFailsFastWhenSeedRowIsMissing() {
    when(alertSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());

    assertThatThrownBy(service::getAlertSettings).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void getAnomalySettingsReturnsTheSeededRow() {
    AnomalyDetectionSettings row = new AnomalyDetectionSettings();
    row.setLookbackDays(30);
    row.setOutlierSigma(3.0);
    row.setMinDelayMinutes(60);
    when(anomalySettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    var res = service.getAnomalySettings();

    assertThat(res.lookbackDays()).isEqualTo(30);
    assertThat(res.outlierSigma()).isEqualTo(3.0);
    assertThat(res.minDelayMinutes()).isEqualTo(60);
  }

  @Test
  void updateAnomalySettingsPersistsNewThresholds() {
    AnomalyDetectionSettings row = new AnomalyDetectionSettings();
    when(anomalySettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(anomalySettings.save(row)).thenReturn(row);

    var res = service.updateAnomalySettings(new UpdateAnomalySettingsRequest(14, 2.5, 30));

    assertThat(res.lookbackDays()).isEqualTo(14);
    assertThat(res.outlierSigma()).isEqualTo(2.5);
    assertThat(res.minDelayMinutes()).isEqualTo(30);

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field)
        .containsExactlyInAnyOrder("lookbackDays", "outlierSigma", "minDelayMinutes");
  }

  @Test
  void updateAnomalySettingsWithUnchangedValuesStagesNothing() {
    AnomalyDetectionSettings row = new AnomalyDetectionSettings();
    row.setLookbackDays(30);
    row.setOutlierSigma(3.0);
    row.setMinDelayMinutes(60);
    when(anomalySettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(anomalySettings.save(row)).thenReturn(row);

    service.updateAnomalySettings(new UpdateAnomalySettingsRequest(30, 3.0, 60));

    assertThat(changeTracker.drainAndClear()).isEmpty();
  }

  @Test
  void getAnomalySettingsFailsFastWhenSeedRowIsMissing() {
    when(anomalySettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());

    assertThatThrownBy(service::getAnomalySettings).isInstanceOf(IllegalStateException.class);
  }

  // --- outbound webhook settings (cahier des charges §9.5) --------------------------------------

  @Test
  void getWebhookSettingsNeverExposesTheSecretValue() {
    WebhookSettings row = new WebhookSettings();
    row.setEnabled(true);
    row.setTargetUrl("https://partner.example.com/hooks/navigation");
    row.setSecretEncrypted(cipher.encrypt("super-secret-webhook-key"));
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    var res = service.getWebhookSettings();

    assertThat(res.enabled()).isTrue();
    assertThat(res.targetUrl()).isEqualTo("https://partner.example.com/hooks/navigation");
    assertThat(res.secretConfigured()).isTrue();
    assertThat(res.toString()).doesNotContain("super-secret-webhook-key");
  }

  @Test
  void updateWebhookSettingsPersistsEncryptedSecretAndStagesABooleanDiffOnly() {
    WebhookSettings row = new WebhookSettings();
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(webhookSettings.save(row)).thenReturn(row);

    var res = service.updateWebhookSettings(new UpdateWebhookSettingsRequest(
        true, "https://partner.example.com/hooks/navigation", "a-long-enough-webhook-secret"));

    assertThat(res.enabled()).isTrue();
    assertThat(res.secretConfigured()).isTrue();
    assertThat(row.getSecretEncrypted()).isNotNull();
    assertThat(cipher.decrypt(row.getSecretEncrypted())).isEqualTo("a-long-enough-webhook-secret");

    List<FieldChange> staged = changeTracker.drainAndClear();
    assertThat(staged).extracting(FieldChange::field)
        .containsExactlyInAnyOrder("enabled", "targetUrl", "secretConfigured");
    // The diff records booleans/URLs only, never the clear-text secret.
    assertThat(staged.toString()).doesNotContain("a-long-enough-webhook-secret");
  }

  @Test
  void updateWebhookSettingsWithBlankSecretKeepsThePreviousOne() {
    WebhookSettings row = new WebhookSettings();
    row.setEnabled(true);
    row.setTargetUrl("https://partner.example.com/hooks/navigation");
    row.setSecretEncrypted(cipher.encrypt("already-stored-secret"));
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    when(webhookSettings.save(row)).thenReturn(row);

    service.updateWebhookSettings(new UpdateWebhookSettingsRequest(
        true, "https://partner.example.com/hooks/navigation", "  "));

    assertThat(cipher.decrypt(row.getSecretEncrypted())).isEqualTo("already-stored-secret");
  }

  @Test
  void enablingWebhookWithoutTargetUrlIsRejected() {
    WebhookSettings row = new WebhookSettings();
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    assertThatThrownBy(() -> service.updateWebhookSettings(
        new UpdateWebhookSettingsRequest(true, null, null)))
        .hasMessageContaining("targetUrl is required");
  }

  @Test
  void nonHttpsTargetUrlIsRejected() {
    WebhookSettings row = new WebhookSettings();
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    assertThatThrownBy(() -> service.updateWebhookSettings(
        new UpdateWebhookSettingsRequest(true, "http://insecure.example.com/hook", null)))
        .hasMessageContaining("https");
  }

  @Test
  void tooShortSecretIsRejected() {
    WebhookSettings row = new WebhookSettings();
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));

    assertThatThrownBy(() -> service.updateWebhookSettings(new UpdateWebhookSettingsRequest(
        false, "https://partner.example.com/hooks/navigation", "tooshort")))
        .hasMessageContaining("16 characters");
  }

  @Test
  void settingASecretWithoutTheServerEncryptionKeyConfiguredIsRejected() {
    WebhookSettings row = new WebhookSettings();
    when(webhookSettings.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(row));
    AdminSettingsService unconfigured = new AdminSettingsService(
        alertSettings, anomalySettings, webhookSettings, new WebhookSecretCipher(""), changeTracker);

    assertThatThrownBy(() -> unconfigured.updateWebhookSettings(new UpdateWebhookSettingsRequest(
        true, "https://partner.example.com/hooks/navigation", "a-long-enough-webhook-secret")))
        .hasMessageContaining("NAVIGATION_WEBHOOK_ENCRYPTION_KEY");
  }
}
