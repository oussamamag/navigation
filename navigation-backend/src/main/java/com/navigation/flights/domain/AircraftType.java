package com.navigation.flights.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Aircraft type reference (SPEC §12), e.g. A320 / Airbus A320, wake category M. */
@Entity
@Table(name = "aircraft_types")
@Getter
@Setter
public class AircraftType extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 8)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  /** Wake-turbulence category (L/M/H/J). */
  @Column(name = "wake_category", length = 1)
  private String wakeCategory;
}
