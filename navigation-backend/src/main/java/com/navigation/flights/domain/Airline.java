package com.navigation.flights.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Airline reference (SPEC §12). */
@Entity
@Table(name = "airlines")
@Getter
@Setter
public class Airline extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 8)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;
}
