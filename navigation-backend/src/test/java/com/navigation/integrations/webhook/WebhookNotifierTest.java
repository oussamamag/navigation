package com.navigation.integrations.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.navigation.admin.domain.WebhookSettings;
import com.navigation.admin.repository.WebhookSettingsRepository;
import com.navigation.alerts.domain.AlertSeverity;
import com.navigation.alerts.domain.AlertType;
import com.navigation.alerts.event.CriticalAlertRaisedEvent;
import com.navigation.audit.service.AuditService;
import com.navigation.security.crypto.WebhookSecretCipher;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Covers the webhook delivery decision tree (cahier des charges §9.5): no-op when disabled/not
 * configured, signed delivery when a secret is set, unsigned delivery when it is not, and that a
 * transport failure or a non-2xx response is swallowed (never thrown back at the alert flow) while
 * still being audited.
 */
@ExtendWith(MockitoExtension.class)
class WebhookNotifierTest {

  @Mock private WebhookSettingsRepository settingsRepository;
  @Mock private WebhookSender sender;
  @Mock private AuditService auditService;

  private WebhookSecretCipher cipher;
  private WebhookNotifier notifier;

  private final CriticalAlertRaisedEvent event = new CriticalAlertRaisedEvent(
      UUID.randomUUID(), AlertType.FLIGHT_CANCELLED, AlertSeverity.CRITICAL,
      "Vol annulé", "AF123 · CDG → ORY", "AF123", Instant.parse("2026-11-07T10:00:00Z"));

  @BeforeEach
  void setUp() {
    cipher = new WebhookSecretCipher("unit-test-webhook-encryption-key-32bytes-min!");
    notifier = new WebhookNotifier(settingsRepository, cipher, sender, auditService,
        new ObjectMapper());
  }

  private static WebhookSettings settings(boolean enabled, String url) {
    WebhookSettings s = new WebhookSettings();
    s.setEnabled(enabled);
    s.setTargetUrl(url);
    return s;
  }

  @Test
  void doesNothingWhenNoSettingsRowExists() {
    when(settingsRepository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.empty());

    notifier.onCriticalAlert(event);

    verify(sender, never()).post(any(), any(), any());
  }

  @Test
  void doesNothingWhenDisabled() {
    when(settingsRepository.findFirstByOrderByCreatedAtAsc())
        .thenReturn(Optional.of(settings(false, "https://partner.example.com/hook")));

    notifier.onCriticalAlert(event);

    verify(sender, never()).post(any(), any(), any());
  }

  @Test
  void doesNothingWhenEnabledButNoTargetUrl() {
    when(settingsRepository.findFirstByOrderByCreatedAtAsc())
        .thenReturn(Optional.of(settings(true, null)));

    notifier.onCriticalAlert(event);

    verify(sender, never()).post(any(), any(), any());
  }

  @Test
  void sendsAnUnsignedPayloadWhenNoSecretIsConfigured() {
    WebhookSettings s = settings(true, "https://partner.example.com/hook");
    when(settingsRepository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(s));
    when(sender.post(any(), any(), any())).thenReturn(200);

    notifier.onCriticalAlert(event);

    ArgumentCaptor<String> signatureCaptor = ArgumentCaptor.forClass(String.class);
    verify(sender).post(eq(URI.create("https://partner.example.com/hook")), any(),
        signatureCaptor.capture());
    assertThat(signatureCaptor.getValue()).isNull();
    verify(auditService).record("system", "WEBHOOK_DELIVERED", "POST",
        "https://partner.example.com/hook", 200, null);
  }

  @Test
  void signsThePayloadWhenASecretIsConfigured() {
    WebhookSettings s = settings(true, "https://partner.example.com/hook");
    s.setSecretEncrypted(cipher.encrypt("a-long-enough-webhook-secret"));
    when(settingsRepository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(s));
    when(sender.post(any(), any(), any())).thenReturn(200);

    notifier.onCriticalAlert(event);

    ArgumentCaptor<byte[]> bodyCaptor = ArgumentCaptor.forClass(byte[].class);
    ArgumentCaptor<String> signatureCaptor = ArgumentCaptor.forClass(String.class);
    verify(sender).post(any(), bodyCaptor.capture(), signatureCaptor.capture());
    assertThat(signatureCaptor.getValue())
        .isEqualTo(WebhookSigner.sign(bodyCaptor.getValue(), "a-long-enough-webhook-secret"));
  }

  @Test
  void aNonTwoXxTargetResponseIsAuditedAsRejectedNotThrown() {
    WebhookSettings s = settings(true, "https://partner.example.com/hook");
    when(settingsRepository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(s));
    when(sender.post(any(), any(), any())).thenReturn(500);

    notifier.onCriticalAlert(event); // must not throw

    verify(auditService).record("system", "WEBHOOK_REJECTED", "POST",
        "https://partner.example.com/hook", 500, null);
  }

  @Test
  void aTransportFailureIsSwallowedAndAudited() {
    WebhookSettings s = settings(true, "https://partner.example.com/hook");
    when(settingsRepository.findFirstByOrderByCreatedAtAsc()).thenReturn(Optional.of(s));
    when(sender.post(any(), any(), any())).thenThrow(new RuntimeException("connect timed out"));

    notifier.onCriticalAlert(event); // must not throw back into the alert flow

    verify(auditService).record(eq("system"), eq("WEBHOOK_FAILED"), eq("POST"),
        eq("https://partner.example.com/hook"), eq(null), eq(null));
  }
}
