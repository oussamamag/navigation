package com.navigation.security.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class MfaDtos {

  private MfaDtos() {}

  /** Returned by {@code POST /users/me/mfa/setup}. MFA is not yet enabled at this point. */
  public record MfaSetupResponse(
      String secret,
      String qrCodeDataUri) {}

  public record MfaStatusResponse(boolean enabled) {}

  public record MfaConfirmRequest(
      @NotBlank @Pattern(regexp = "\\d{6}", message = "Code à 6 chiffres attendu") String code) {}

  public record MfaDisableRequest(
      @NotBlank String currentPassword,
      @NotBlank @Pattern(regexp = "\\d{6}", message = "Code à 6 chiffres attendu") String code) {}
}
