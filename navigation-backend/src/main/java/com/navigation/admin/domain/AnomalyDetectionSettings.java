package com.navigation.admin.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Admin-configurable statistical anomaly-detection thresholds (SPEC §3.11/§9.3 "gestion des
 * seuils statistiques").
 *
 * <p>Single-row table: {@link com.navigation.anomalies.service.AnomalyDetector} reads the most
 * recently created row at the start of every scan (falling back to the YAML {@code @Value}
 * defaults only if the table is ever empty). Replaces the previously hardcoded
 * {@code navigation.anomalies.lookback-days} / {@code outlier-sigma} / {@code min-delay-minutes}
 * properties, which are now just the seed values inserted by Liquibase and the in-code fallback.
 */
@Entity
@Table(name = "anomaly_detection_settings")
@Getter
@Setter
public class AnomalyDetectionSettings extends AuditableEntity {

  @Column(name = "lookback_days", nullable = false)
  private int lookbackDays;

  @Column(name = "outlier_sigma", nullable = false)
  private double outlierSigma;

  @Column(name = "min_delay_minutes", nullable = false)
  private int minDelayMinutes;
}
