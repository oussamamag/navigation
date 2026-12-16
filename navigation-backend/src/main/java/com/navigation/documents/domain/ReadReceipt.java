package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * Proof that a user has read a distributed document (SPEC §3.5 read receipts). At most one receipt
 * per (document, user) — re-marking is idempotent.
 */
@Entity
@Table(
    name = "read_receipts",
    uniqueConstraints = @UniqueConstraint(
        name = "uq_read_receipts_doc_user", columnNames = {"document_id", "user_login"}))
@Getter
@Setter
public class ReadReceipt extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "document_id", nullable = false)
  private Document document;

  @Column(name = "user_login", nullable = false, length = 64)
  private String userLogin;

  @Column(name = "read_at", nullable = false)
  private Instant readAt = Instant.now();
}
