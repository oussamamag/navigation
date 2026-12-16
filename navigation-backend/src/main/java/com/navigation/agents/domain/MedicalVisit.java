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

/**
 * A medical fitness check ("visite médicale") for an agent (SPEC §8.5). Append-only: a correction
 * is recorded as a new visit rather than editing a past one, matching this app's audit philosophy.
 */
@Entity
@Table(name = "medical_visits")
@Getter
@Setter
public class MedicalVisit extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "agent_id", nullable = false)
  private Agent agent;

  @Column(name = "visit_date", nullable = false)
  private LocalDate visitDate;

  @Column(name = "examiner", length = 160)
  private String examiner;

  @Enumerated(EnumType.STRING)
  @Column(name = "result", nullable = false, length = 32)
  private MedicalVisitResult result;

  /** Free text; only meaningful when {@link #result} carries a restriction. */
  @Column(name = "restrictions", length = 500)
  private String restrictions;

  @Column(name = "next_due_date")
  private LocalDate nextDueDate;
}
