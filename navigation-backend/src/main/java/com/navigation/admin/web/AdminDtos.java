package com.navigation.admin.web;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** DTOs for the Administration module (SPEC §3.11/§9.3). Never expose JPA entities over HTTP. */
public final class AdminDtos {

  private AdminDtos() {}

  // --- reference-data categories (document categories / certification types) ----------------

  public record CategoryResponse(UUID id, String code, String name, boolean active) {}

  public record CreateCategoryRequest(
      @NotBlank @Pattern(regexp = "^[A-Z0-9_]{2,32}$",
          message = "code must be 2-32 upper-case letters/digits/underscore") String code,
      @NotBlank @Size(max = 120) String name) {}

  public record UpdateCategoryRequest(@NotBlank @Size(max = 120) String name) {}

  public record CertificationTypeResponse(
      UUID id, String code, String name, Integer validityMonths, boolean active) {}

  public record CreateCertificationTypeRequest(
      @NotBlank @Pattern(regexp = "^[A-Z0-9_]{2,32}$",
          message = "code must be 2-32 upper-case letters/digits/underscore") String code,
      @NotBlank @Size(max = 120) String name,
      @Min(1) @Max(600) Integer validityMonths) {}

  public record UpdateCertificationTypeRequest(
      @NotBlank @Size(max = 120) String name,
      @Min(1) @Max(600) Integer validityMonths) {}

  // --- alert threshold settings ----------------------------------------------------------------

  public record AlertSettingsResponse(
      int certificationsExpiryWarningDays,
      int aisExpiryWarningDays,
      int medicalVisitDueWarningDays,
      int documentRetentionDays) {}

  public record UpdateAlertSettingsRequest(
      @Min(1) @Max(365) int certificationsExpiryWarningDays,
      @Min(1) @Max(365) int aisExpiryWarningDays,
      @Min(1) @Max(365) int medicalVisitDueWarningDays,
      @Min(30) @Max(3650) int documentRetentionDays) {}

  // --- statistical anomaly-detection threshold settings -----------------------------------------

  public record AnomalySettingsResponse(
      int lookbackDays, double outlierSigma, int minDelayMinutes) {}

  public record UpdateAnomalySettingsRequest(
      @Min(1) @Max(365) int lookbackDays,
      @DecimalMin("0.1") @Max(10) double outlierSigma,
      @Min(0) @Max(1440) int minDelayMinutes) {}

  // --- outbound webhook settings (cahier des charges §9.5 "intégration systèmes tiers") --------

  /** {@code secretConfigured} tells the UI a secret is set without ever exposing it. */
  public record WebhookSettingsResponse(
      boolean enabled, String targetUrl, boolean secretConfigured) {}

  /**
   * {@code secret} is write-only and optional on update: blank/omitted leaves the previously
   * stored secret unchanged (so the admin screen never needs to redisplay it to "keep" it).
   */
  public record UpdateWebhookSettingsRequest(
      @NotNull Boolean enabled,
      @Size(max = 512) String targetUrl,
      @Size(max = 256) String secret) {}
}
