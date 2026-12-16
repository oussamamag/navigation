package com.navigation.admin.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Admin-configurable alert thresholds (SPEC §3.11/§9.3 "configuration des alertes").
 *
 * <p>Single-row table: {@link com.navigation.alerts.service.AlertGenerator} reads the most
 * recently created row at the start of every scan (falling back to the YAML {@code @Value}
 * defaults only if the table is ever empty). Replaces the previously hardcoded
 * {@code navigation.certifications.expiry-warning-days} / {@code navigation.ais.expiry-warning-days}
 * / {@code navigation.medical-visits.due-warning-days} properties, which are now just the seed
 * values inserted by Liquibase and the in-code fallback.
 */
@Entity
@Table(name = "alert_settings")
@Getter
@Setter
public class AlertSettings extends AuditableEntity {

  @Column(name = "certifications_expiry_warning_days", nullable = false)
  private int certificationsExpiryWarningDays;

  @Column(name = "ais_expiry_warning_days", nullable = false)
  private int aisExpiryWarningDays;

  @Column(name = "medical_visit_due_warning_days", nullable = false)
  private int medicalVisitDueWarningDays;

  /**
   * Document retention window (SPEC §8.6 "archivage"): a PUBLISHED or REJECTED document whose last
   * change is older than this many days is past its retention window. {@code
   * com.navigation.alerts.service.AlertGenerator} raises a {@code DOCUMENT_RETENTION_DUE} alert for
   * a human to review and archive — it never archives automatically (same human-in-the-loop
   * convention as every other alert this generator raises).
   */
  @Column(name = "document_retention_days", nullable = false)
  private int documentRetentionDays;
}
