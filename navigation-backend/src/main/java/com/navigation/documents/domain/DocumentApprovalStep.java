package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * One recorded step of a document's validation workflow (SPEC §3.8 / §3.11 validation history).
 * Every legal transition writes exactly one immutable row: what changed, who decided it, when and
 * why. Ordered by {@link #decidedAt} they form the document's audit-grade validation timeline.
 */
@Entity
@Table(name = "document_approval_steps")
@Getter
@Setter
public class DocumentApprovalStep extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "document_id", nullable = false)
  private Document document;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_state", nullable = false, length = 20)
  private ValidationState fromState;

  @Enumerated(EnumType.STRING)
  @Column(name = "to_state", nullable = false, length = 20)
  private ValidationState toState;

  @Enumerated(EnumType.STRING)
  @Column(name = "action", nullable = false, length = 20)
  private ValidationAction action;

  /** Login of the user who performed the transition (their own right or a delegation). */
  @Column(name = "actor", nullable = false, length = 64)
  private String actor;

  @Column(name = "decided_at", nullable = false)
  private Instant decidedAt = Instant.now();

  /** Free-text justification; mandatory for {@link ValidationAction#REJECT}. */
  @Column(name = "comment", length = 1000)
  private String comment;
}
