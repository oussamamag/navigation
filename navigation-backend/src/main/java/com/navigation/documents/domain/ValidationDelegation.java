package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * A reviewer/approver ({@link #delegator}) hands their {@code DOCUMENTS:VALIDATE} authority to
 * another user ({@link #delegate}) for a time window (SPEC §3.8 delegation). Scope is a single
 * document when {@link #documentId} is set, or global when it is null. A delegation is <em>active</em>
 * when it is not revoked and today falls within [{@link #fromDate}, {@link #toDate}]. The permission
 * check for review/approve actions accepts an active delegation in place of the user's own right.
 */
@Entity
@Table(name = "validation_delegations")
@Getter
@Setter
public class ValidationDelegation extends AuditableEntity {

  /** Target document, or {@code null} for a global delegation across all documents. */
  @Column(name = "document_id")
  private UUID documentId;

  @Column(name = "delegator", nullable = false, length = 64)
  private String delegator;

  @Column(name = "delegate", nullable = false, length = 64)
  private String delegate;

  @Column(name = "from_date", nullable = false)
  private LocalDate fromDate;

  /** Inclusive end date; {@code null} means open-ended. */
  @Column(name = "to_date")
  private LocalDate toDate;

  /** Set when the delegation is revoked early; a revoked delegation is never active. */
  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "note", length = 500)
  private String note;
}
