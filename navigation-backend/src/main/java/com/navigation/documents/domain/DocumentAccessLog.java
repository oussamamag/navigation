package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * Records document accesses (downloads) for traceability (SPEC §8.6 / §9.4). A dedicated table now;
 * it can feed the central audit log once the audit module (Phase 1H) lands.
 */
@Entity
@Table(name = "document_access_log")
@Getter
@Setter
public class DocumentAccessLog extends AuditableEntity {

  @Column(name = "document_id", nullable = false)
  private UUID documentId;

  @Column(name = "version_number")
  private Integer versionNumber;

  @Column(name = "username", nullable = false, length = 64)
  private String username;

  @Column(name = "action", nullable = false, length = 32)
  private String action;
}
