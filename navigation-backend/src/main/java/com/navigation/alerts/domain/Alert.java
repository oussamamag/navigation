package com.navigation.alerts.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A cross-cutting operational alert surfaced in the alert center (SPEC §8.5 pre-expiry alerts,
 * §19.1 alert center). Generated from live sources (certifications, flights, apron incidents),
 * deduplicated by {@code dedupeKey}, and acknowledgeable.
 */
@Entity
@Table(name = "alerts")
@Getter
@Setter
public class Alert extends AuditableEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = 24)
  private AlertType type;

  @Enumerated(EnumType.STRING)
  @Column(name = "severity", nullable = false, length = 16)
  private AlertSeverity severity;

  @Column(name = "title", nullable = false, length = 160)
  private String title;

  @Column(name = "message", nullable = false, length = 1000)
  private String message;

  /** Human-readable source reference (matricule, flight number…). */
  @Column(name = "source_ref", length = 64)
  private String sourceRef;

  /** Natural key used to avoid re-creating the same alert on each scan. */
  @Column(name = "dedupe_key", nullable = false, unique = true, length = 128)
  private String dedupeKey;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 16)
  private AlertStatus status = AlertStatus.OPEN;

  @Column(name = "acknowledged_by", length = 64)
  private String acknowledgedBy;

  @Column(name = "acknowledged_at")
  private Instant acknowledgedAt;
}
