package com.navigation.audit.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * An immutable audit record (SPEC §9.4 / §15). {@code createdAt} is the event timestamp.
 * Written for every mutating API action and for logins.
 */
@Entity
@Table(name = "audit_logs")
@Getter
@Setter
public class AuditLog extends AuditableEntity {

  /** Who performed the action (username, or "anonymous"). */
  @Column(name = "actor", nullable = false, length = 64)
  private String actor;

  /** Semantic action: LOGIN, CREATE, UPDATE, DELETE, ACTION. */
  @Column(name = "action", nullable = false, length = 32)
  private String action;

  @Column(name = "http_method", length = 8)
  private String httpMethod;

  @Column(name = "path", length = 512)
  private String path;

  @Column(name = "status_code")
  private Integer statusCode;

  @Column(name = "ip", length = 64)
  private String ip;
}
