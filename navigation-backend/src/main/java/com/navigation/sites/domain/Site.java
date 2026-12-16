package com.navigation.sites.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * A physical / geographic site of the air-navigation service provider (HQ, control centre, station).
 * Multi-site supervision (Phase 4) rolls organizational {@code services} — and, through them, agents
 * and their certifications — up to the site they belong to.
 */
@Entity
@Table(name = "sites")
@Getter
@Setter
public class Site extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 16)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  /** ICAO location indicator, e.g. "DAAG" for Alger. */
  @Column(name = "icao_code", length = 8)
  private String icaoCode;

  @Column(name = "city", length = 120)
  private String city;

  @Column(name = "country", length = 80)
  private String country;

  /** IANA time-zone id, e.g. "Africa/Algiers". Defaults to UTC. */
  @Column(name = "timezone", nullable = false, length = 64)
  private String timezone = "UTC";

  @Column(name = "active", nullable = false)
  private boolean active = true;

  @Column(name = "latitude")
  private Double latitude;

  @Column(name = "longitude")
  private Double longitude;
}
