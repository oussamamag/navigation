package com.navigation.admin.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Admin-configurable outbound webhook (cahier des charges §9.5 "intégration possible avec
 * systèmes tiers"). Single-row table, same convention as {@link AlertSettings} /
 * {@link AnomalyDetectionSettings}: {@code WebhookNotifier} reads the current row whenever a
 * notifiable event occurs (a new CRITICAL alert, SPEC §19.1 alert center), so a change made via
 * {@code PUT /api/v1/admin/settings/webhook} takes effect on the very next event, no restart.
 *
 * <p>{@link #secretEncrypted} is never returned over HTTP in clear (see
 * {@code AdminDtos.WebhookSettingsResponse}, which only exposes a {@code secretConfigured}
 * boolean) and is encrypted at rest with {@code WebhookSecretCipher} (AES-256-GCM), the same
 * building block already used for TOTP secrets — this project's established convention for a
 * value that must be stored and later read back, not one-way hashed.
 */
@Entity
@Table(name = "webhook_settings")
@Getter
@Setter
public class WebhookSettings extends AuditableEntity {

  @Column(name = "enabled", nullable = false)
  private boolean enabled;

  /** Absolute {@code https} URL with no embedded credentials; validated by the service layer. */
  @Column(name = "target_url", length = 512)
  private String targetUrl;

  /** {@code Base64(iv || ciphertext+tag)} — see {@code WebhookSecretCipher}. Null = no secret set. */
  @Column(name = "secret_encrypted", length = 512)
  private String secretEncrypted;
}
