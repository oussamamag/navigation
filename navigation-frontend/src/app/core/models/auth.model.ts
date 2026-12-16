export interface LoginRequest {
  username: string;
  password: string;
}

export interface AuthUser {
  username: string;
  email: string;
  roles: string[];
  permissions: string[];
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: AuthUser;
}

/** SPEC §9.1 MFA: the challenge handed back by /auth/login when the account has TOTP enabled. */
export interface MfaChallenge {
  mfaToken: string;
  expiresInSeconds: number;
}

/** Result of POST /auth/login — either a real token, or a challenge requiring a TOTP code next. */
export interface LoginResponse {
  status: 'AUTHENTICATED' | 'MFA_REQUIRED';
  token: TokenResponse | null;
  mfaChallenge: MfaChallenge | null;
}

export interface MfaVerifyRequest {
  mfaToken: string;
  code: string;
}
