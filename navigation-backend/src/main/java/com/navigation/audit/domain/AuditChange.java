package com.navigation.audit.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/**
 * One changed field captured for an {@link AuditLog} UPDATE entry (SPEC §9.4 "historique des
 * modifications avec avant/après"). Several rows share one {@code auditLogId} when an update
 * touches multiple fields. Only fields whose value actually changed are stored — never a full
 * entity dump — and only for the entities wired up in the owning services (see
 * {@code AuditChangeTracker} usages): agents, users, admin reference-data/settings, and document
 * metadata. Certification renewals, document validation states, and apron coordination already
 * have their own dedicated before/after trails and are deliberately NOT duplicated here.
 */
@Entity
@Table(name = "audit_changes")
@Getter
@Setter
public class AuditChange extends AuditableEntity {

  @Column(name = "audit_log_id", nullable = false)
  private UUID auditLogId;

  @Column(name = "field_name", nullable = false, length = 100)
  private String fieldName;

  @Column(name = "old_value", columnDefinition = "text")
  private String oldValue;

  @Column(name = "new_value", columnDefinition = "text")
  private String newValue;
}
