package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** An immutable version of a document's binary content plus its file metadata (SPEC §8.6). */
@Entity
@Table(name = "document_versions")
@Getter
@Setter
public class DocumentVersion extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "document_id", nullable = false)
  private Document document;

  @Column(name = "version_number", nullable = false)
  private int versionNumber;

  @Column(name = "file_name", nullable = false, length = 255)
  private String fileName;

  @Column(name = "content_type", length = 120)
  private String contentType;

  @Column(name = "size_bytes", nullable = false)
  private long sizeBytes;

  /** Opaque key into {@link com.navigation.documents.storage.DocumentStorage}. */
  @Column(name = "storage_key", nullable = false, length = 64)
  private String storageKey;

  @Column(name = "note", length = 500)
  private String note;
}
