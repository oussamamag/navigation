package com.navigation.security.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Step 2 of an MFA login: the short-lived challenge token from {@link LoginResponse} plus a TOTP code. */
public record MfaVerifyRequest(
    @NotBlank String mfaToken,
    @NotBlank @Pattern(regexp = "\\d{6}", message = "Code à 6 chiffres attendu") String code) {}
