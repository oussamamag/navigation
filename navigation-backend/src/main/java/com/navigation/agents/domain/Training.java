package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** A training record ("formation") completed by an agent (SPEC §8.5). */
@Entity
@Table(name = "trainings")
@Getter
@Setter
public class Training extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "agent_id", nullable = false)
  private Agent agent;

  @Column(name = "title", nullable = false, length = 160)
  private String title;

  @Column(name = "provider", length = 160)
  private String provider;

  @Column(name = "completion_date", nullable = false)
  private LocalDate completionDate;

  @Column(name = "duration_hours")
  private Integer durationHours;

  @Enumerated(EnumType.STRING)
  @Column(name = "outcome", nullable = false, length = 16)
  private TrainingOutcome outcome;

  @Column(name = "certificate_reference", length = 80)
  private String certificateReference;
}
