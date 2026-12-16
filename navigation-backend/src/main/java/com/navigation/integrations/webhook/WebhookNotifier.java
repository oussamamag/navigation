package com.navigation.integrations.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.navigation.admin.domain.WebhookSettings;
import com.navigation.admin.repository.WebhookSettingsRepository;
import com.navigation.alerts.event.CriticalAlertRaisedEvent;
import com.navigation.audit.service.AuditService;
import com.navigation.security.crypto.WebhookSecretCipher;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.util.StringUtils;

/**
 * Notifies the admin-configured external URL when a CRITICAL alert is raised (cahier des charges
 * §9.5 "intégration possible avec systèmes tiers"). Runs after the alert's transaction commits, on
 * the async executor, so a slow or unreachable third party never delays alert generation, and a
 * delivery failure never rolls back or re-raises the alert it was trying to report (same
 * "never breaks the audited flow" convention as {@link AuditService}).
 *
 * <p>The outbound payload is signed with HMAC-SHA256 ({@link WebhookSigner}) whenever an admin has
 * configured a secret, exactly like a GitHub webhook's {@code X-Hub-Signature-256} — the receiving
 * system recomputes the HMAC over the raw body and rejects anything that does not match, so a
 * forged or tampered delivery is detectable on the receiving end without Navigation needing any
 * inbound trust relationship.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookNotifier {

  private final WebhookSettingsRepository settingsRepository;
  private final WebhookSecretCipher cipher;
  private final WebhookSender sender;
  private final AuditService auditService;
  private final ObjectMapper objectMapper;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onCriticalAlert(CriticalAlertRaisedEvent event) {
    WebhookSettings settings = settingsRepository.findFirstByOrderByCreatedAtAsc().orElse(null);
    if (settings == null || !settings.isEnabled() || !StringUtils.hasText(settings.getTargetUrl())) {
      return;
    }
    try {
      byte[] body = objectMapper.writeValueAsBytes(toPayload(event));
      String signature = signatureFor(settings, body);
      int status = sender.post(URI.create(settings.getTargetUrl()), body, signature);
      boolean delivered = status >= 200 && status < 300;
      auditService.record("system", delivered ? "WEBHOOK_DELIVERED" : "WEBHOOK_REJECTED", "POST",
          settings.getTargetUrl(), delivered ? 200 : status, null);
      if (!delivered) {
        log.warn("Webhook delivery for alert {} rejected by target: HTTP {}", event.alertId(), status);
      }
    } catch (Exception e) {
      // Class name only: the exception message can echo the target URL or an internal host name.
      log.warn("Webhook delivery failed for alert {}: {}", event.alertId(), e.getClass().getSimpleName());
      auditService.record("system", "WEBHOOK_FAILED", "POST", settings.getTargetUrl(), null, null);
    }
  }

  /** Null when no secret is configured — the admin settings screen warns the delivery is unsigned. */
  private String signatureFor(WebhookSettings settings, byte[] body) {
    if (settings.getSecretEncrypted() == null || !cipher.isConfigured()) {
      return null;
    }
    return WebhookSigner.sign(body, cipher.decrypt(settings.getSecretEncrypted()));
  }

  private static Map<String, Object> toPayload(CriticalAlertRaisedEvent event) {
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("event", "ALERT_CRITICAL");
    payload.put("alertId", event.alertId());
    payload.put("alertType", event.type());
    payload.put("severity", event.severity());
    payload.put("title", event.title());
    payload.put("message", event.message());
    payload.put("sourceRef", event.sourceRef());
    payload.put("occurredAt", event.occurredAt().toString());
    return payload;
  }
}
