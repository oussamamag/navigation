package com.navigation.security.ldap;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * LDAP / Active Directory configuration (Phase 3E, SPEC §3.1 / §6.1).
 *
 * <p><b>Feature flag.</b> {@link #enabled} defaults to {@code false}: when off, the LDAP beans are
 * not created (see {@code SpringSecurityLdapDirectory}) and the local JWT login is the only path —
 * so enabling this integration never disturbs existing authentication.
 *
 * <p><b>No secrets in source.</b> Every value comes from {@code application.yml} placeholders backed
 * by environment variables (e.g. {@code Navigation_LDAP_MANAGER_PASSWORD}). Defaults here are safe,
 * non-secret shapes only. The manager password is never exposed by any endpoint or DTO.
 */
@Component
@ConfigurationProperties(prefix = "navigation.ldap")
@Getter
@Setter
public class LdapProperties {

  /** Master switch. When false, no LDAP bean is instantiated and only local login works. */
  private boolean enabled = false;

  /** Directory URL, e.g. {@code ldap://ad.example.mil:389} or {@code ldaps://...:636}. */
  private String url;

  /** Root DN the searches are relative to, e.g. {@code dc=example,dc=mil}. */
  private String baseDn = "";

  /** Service-account DN used to bind for searches (never a user credential). */
  private String managerDn;

  /** Service-account password — supplied via env only; never logged or returned. */
  private String managerPassword;

  /** User search base relative to {@link #baseDn}, e.g. {@code ou=people}. */
  private String userSearchBase = "";

  /** User search filter; {@code {0}} is the submitted login. */
  private String userSearchFilter = "(uid={0})";

  /** Attribute carrying the user's e-mail (AD: {@code mail}). */
  private String emailAttribute = "mail";

  /** Attribute carrying the user's display name (AD: {@code displayName} or {@code cn}). */
  private String displayNameAttribute = "cn";

  /** Group search base relative to {@link #baseDn}, e.g. {@code ou=groups}. */
  private String groupSearchBase = "";

  /** Group membership filter; {@code {0}} is the user DN. */
  private String groupSearchFilter = "(member={0})";

  /** Group attribute whose value is the mappable group name (usually {@code cn}). */
  private String groupRoleAttribute = "cn";

  /**
   * LDAP group → Navigation role-code mapping. Keys are matched case-insensitively. Example:
   * {@code {"navigation-admins": "ADMIN", "controllers": "ATC"}}.
   */
  private Map<String, String> groupRoleMappings = new LinkedHashMap<>();

  /**
   * Optional fallback role code granted to any provisioned user whose groups map to nothing
   * (keeps them authenticated but least-privileged). Leave blank to grant no fallback.
   */
  private String defaultRole = "CONSULTATION";
}
