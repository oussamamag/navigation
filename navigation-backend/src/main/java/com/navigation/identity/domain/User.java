package com.navigation.identity.domain;

import com.navigation.common.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;

/** An application user (SPEC §9.2). Authenticates with username + BCrypt password, holds roles. */
@Entity
@Table(name = "users")
@Getter
@Setter
public class User extends AuditableEntity {

  @Column(name = "username", nullable = false, unique = true, length = 64)
  private String username;

  @Column(name = "email", nullable = false, unique = true, length = 160)
  private String email;

  @Column(name = "password_hash", nullable = false)
  private String passwordHash;

  @Column(name = "enabled", nullable = false)
  private boolean enabled = true;

  @Column(name = "failed_login_attempts", nullable = false)
  private int failedLoginAttempts = 0;

  @Column(name = "locked_until")
  private Instant lockedUntil;

  /** TOTP/MFA (SPEC §9.1). True only once the user has confirmed a valid code for the secret below. */
  @Column(name = "mfa_enabled", nullable = false)
  private boolean mfaEnabled = false;

  /**
   * AES-256-GCM ciphertext of the TOTP secret (see {@code TotpSecretCipher}) — never stored in
   * clear. Set as soon as enrollment starts (before {@link #mfaEnabled} flips to true) so the
   * pending secret survives across requests until the user confirms it with a valid code.
   */
  @Column(name = "mfa_secret_encrypted")
  private String mfaSecretEncrypted;

  @ManyToMany(fetch = FetchType.EAGER)
  @JoinTable(
      name = "user_roles",
      joinColumns = @JoinColumn(name = "user_id"),
      inverseJoinColumns = @JoinColumn(name = "role_id"))
  private Set<Role> roles = new HashSet<>();
}
