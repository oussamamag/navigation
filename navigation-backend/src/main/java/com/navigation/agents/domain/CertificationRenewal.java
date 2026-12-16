package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/**
 * One row per date change applied to a {@link Certification} (SPEC §8.5 "historique des
 * renouvellements") — captures the before/after issue/expiry dates and who made the change.
 */
@Entity
@Table(name = "certification_renewals")
@Getter
@Setter
public class CertificationRenewal extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "certification_id", nullable = false)
  private Certification certification;

  @Column(name = "previous_issue_date")
  private LocalDate previousIssueDate;

  @Column(name = "previous_expiry_date")
  private LocalDate previousExpiryDate;

  @Column(name = "new_issue_date")
  private LocalDate newIssueDate;

  @Column(name = "new_expiry_date")
  private LocalDate newExpiryDate;

  @Column(name = "renewed_by", length = 64)
  private String renewedBy;

  @Column(name = "renewed_at", nullable = false)
  private Instant renewedAt;
}
