package com.navigation.flights.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Airport reference (SPEC §12), e.g. LFPG / Paris-Charles de Gaulle. */
@Entity
@Table(name = "airports")
@Getter
@Setter
public class Airport extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 8)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;
}
