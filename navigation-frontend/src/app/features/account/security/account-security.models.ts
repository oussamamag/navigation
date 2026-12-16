export interface MfaStatus {
  enabled: boolean;
}

/** Returned by /mfa/setup. MFA is NOT enabled yet at this point — a valid code must be confirmed. */
export interface MfaSetupResponse {
  secret: string;
  qrCodeDataUri: string;
}

/** One active login session (SPEC §9.1 session management). */
export interface SessionInfo {
  id: string;
  deviceLabel: string | null;
  ip: string | null;
  createdAt: string;
  lastSeenAt: string;
  expiresAt: string;
  current: boolean;
}
