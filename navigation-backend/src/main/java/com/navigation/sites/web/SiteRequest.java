package com.navigation.sites.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Create / update payload for a site. {@code timezone} defaults to UTC server-side when blank. */
public record SiteRequest(
    @NotBlank @Size(max = 16) String code,
    @NotBlank @Size(max = 120) String name,
    @Size(max = 8) String icaoCode,
    @Size(max = 120) String city,
    @Size(max = 80) String country,
    @Size(max = 64) String timezone,
    boolean active,
    @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
    @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {}
