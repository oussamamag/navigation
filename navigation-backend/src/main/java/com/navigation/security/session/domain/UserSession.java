package com.navigation.security.session.domain;

import com.navigation.common.domain.AuditableEntity;
import com.navigation.identity.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/**
 * A session created at login (local, LDAP, or after MFA confirmation). Its {@link #getId()}
 * (inherited UUID primary key) is embedded as the {@code sid} claim in the JWT issued for that
 * login, so {@code JwtAuthenticationFilter} can reject requests carrying a revoked session even
 * though the JWT itself has not structurally expired yet (SPEC §9.1 session management).
 */
@Entity
@Table(name = "user_sessions")
@Getter
@Setter
public class UserSession extends AuditableEntity {

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "device_label", length = 255)
  private String deviceLabel;

  @Column(name = "ip", length = 64)
  private String ip;

  @Column(name = "user_agent", length = 255)
  private String userAgent;

  @Column(name = "last_seen_at", nullable = false)
  private Instant lastSeenAt;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  public boolean isActive(Instant now) {
    return revokedAt == null && expiresAt.isAfter(now);
  }
}
