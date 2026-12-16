package com.navigation.agents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** A certification/qualification held by an agent, with issue and (optional) expiry dates. */
@Entity
@Table(name = "certifications")
@Getter
@Setter
public class Certification extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "agent_id", nullable = false)
  private Agent agent;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "type_id", nullable = false)
  private CertificationType type;

  @Column(name = "reference", length = 80)
  private String reference;

  @Column(name = "issue_date")
  private LocalDate issueDate;

  @Column(name = "expiry_date")
  private LocalDate expiryDate;

  @Column(name = "notes", length = 500)
  private String notes;

  /** Opaque key into {@link com.navigation.documents.storage.DocumentStorage}, when a justificatif is attached. */
  @Column(name = "attachment_storage_key", length = 64)
  private String attachmentStorageKey;

  @Column(name = "attachment_file_name", length = 255)
  private String attachmentFileName;

  @Column(name = "attachment_content_type", length = 120)
  private String attachmentContentType;

  @Column(name = "attachment_size_bytes")
  private Long attachmentSizeBytes;
}
