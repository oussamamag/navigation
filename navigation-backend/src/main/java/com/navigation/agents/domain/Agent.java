package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** An operational/administrative agent whose qualifications are tracked (SPEC §8.5). */
@Entity
@Table(name = "agents")
@Getter
@Setter
public class Agent extends AuditableEntity {

  @Column(name = "matricule", nullable = false, unique = true, length = 32)
  private String matricule;

  @Column(name = "first_name", nullable = false, length = 80)
  private String firstName;

  @Column(name = "last_name", nullable = false, length = 80)
  private String lastName;

  /** Job function, e.g. "Contrôleur", "Chef de quart". */
  @Column(name = "job_function", length = 120)
  private String jobFunction;

  /** Grade/rank, tracked separately from job function per SPEC §8.5. */
  @Column(name = "grade", length = 120)
  private String grade;

  @Column(name = "email", length = 160)
  private String email;

  @Column(name = "active", nullable = false)
  private boolean active = true;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "service_id")
  private OrgService service;

  @OneToMany(mappedBy = "agent", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<Certification> certifications = new ArrayList<>();
}
