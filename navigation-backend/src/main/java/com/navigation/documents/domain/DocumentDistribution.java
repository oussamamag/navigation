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
 * A targeted distribution of a document to a role, service or single user (SPEC §3.5). One row per
 * (document, target); the caller's identity is matched against these when building their AIS inbox.
 */
@Entity
@Table(name = "document_distributions")
@Getter
@Setter
public class DocumentDistribution extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "document_id", nullable = false)
  private Document document;

  @Enumerated(EnumType.STRING)
  @Column(name = "target_type", nullable = false, length = 16)
  private DistributionTargetType targetType;

  /** Role code, service code or user login depending on {@link #targetType}. */
  @Column(name = "target_ref", nullable = false, length = 64)
  private String targetRef;

  @Column(name = "distributed_by", nullable = false, length = 64)
  private String distributedBy;

  @Column(name = "distributed_at", nullable = false)
  private Instant distributedAt = Instant.now();

  @Column(name = "note", length = 500)
  private String note;
}
