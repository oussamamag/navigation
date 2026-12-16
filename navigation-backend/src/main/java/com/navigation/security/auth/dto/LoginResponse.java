package com.navigation.security.auth.dto;

/**
 * Result of {@code POST /auth/login} (SPEC §9.1 MFA). Either {@code AUTHENTICATED} — the normal,
 * non-MFA case, {@code token} is populated — or {@code MFA_REQUIRED} — correct password, but a
 * 6-digit TOTP code must now be submitted to {@code POST /auth/mfa/verify} using
 * {@code mfaChallenge.mfaToken} before a real JWT is issued.
 */
public record LoginResponse(
    Status status,
    TokenResponse token,
    MfaChallenge mfaChallenge) {

  public enum Status { AUTHENTICATED, MFA_REQUIRED }

  public record MfaChallenge(String mfaToken, long expiresInSeconds) {}

  public static LoginResponse authenticated(TokenResponse token) {
    return new LoginResponse(Status.AUTHENTICATED, token, null);
  }

  public static LoginResponse mfaRequired(String mfaToken, long expiresInSeconds) {
    return new LoginResponse(Status.MFA_REQUIRED, null, new MfaChallenge(mfaToken, expiresInSeconds));
  }
}
