package com.navigation.documents.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Documentary category (SPEC §8.3 / §12): AIP, SUP, AIC, procedures, notes, circulars, quality… */
@Entity
@Table(name = "document_categories")
@Getter
@Setter
public class DocumentCategory extends AuditableEntity {

  @Column(name = "code", nullable = false, unique = true, length = 32)
  private String code;

  @Column(name = "name", nullable = false, length = 120)
  private String name;

  /**
   * Soft-disable flag (Admin module, SPEC §3.11/§9.3). Deactivated categories drop out of the
   * create/filter pickers but stay valid for documents that already reference them — never hard
   * deleted, since existing documents may point at the row.
   */
  @Column(name = "active", nullable = false)
  private boolean active = true;
}
