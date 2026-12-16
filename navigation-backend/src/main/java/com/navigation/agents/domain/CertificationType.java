package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Reference catalog of certification kinds (licence, qualification, tower/radar rating,
 * safety, aeronautical English, medical fitness, periodic recycling — SPEC §8.5).
 */
@Entity
@Table(name = "certification_types")
@Getter
@Setter
public class CertificationType extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 32)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  /** Typical validity in months (informational; nullable when not time-bound). */
  @Column(name = "validity_months")
  private Integer validityMonths;

  /**
   * Soft-disable flag (Admin module, SPEC §3.11/§9.3). Deactivated types drop out of the
   * create/filter pickers but stay valid for certifications that already reference them — never
   * hard deleted, since existing certifications may point at the row.
   */
  @Column(name = "active", nullable = false)
  private boolean active = true;
}
