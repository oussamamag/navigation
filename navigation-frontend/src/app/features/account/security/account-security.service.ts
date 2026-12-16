import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { MfaSetupResponse, MfaStatus, SessionInfo } from './account-security.models';

/**
 * Self-service MFA enrollment + session management (SPEC §9.1 "authentification forte" /
 * "gestion des sessions"). Every call here acts on the caller's own account — the backend
 * resolves the target user from the JWT, never from a parameter, so there is nothing to guard
 * client-side beyond requiring a login (handled by authGuard on the parent route).
 */
@Injectable({ providedIn: 'root' })
export class AccountSecurityService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/users/me`;

  getMfaStatus(): Observable<MfaStatus> {
    return this.http.get<MfaStatus>(`${this.base}/mfa/status`);
  }

  setupMfa(): Observable<MfaSetupResponse> {
    return this.http.post<MfaSetupResponse>(`${this.base}/mfa/setup`, {});
  }

  confirmMfa(code: string): Observable<void> {
    return this.http.post<void>(`${this.base}/mfa/confirm`, { code });
  }

  disableMfa(currentPassword: string, code: string): Observable<void> {
    return this.http.post<void>(`${this.base}/mfa/disable`, { currentPassword, code });
  }

  listSessions(): Observable<SessionInfo[]> {
    return this.http.get<SessionInfo[]>(`${this.base}/sessions`);
  }

  revokeSession(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/sessions/${id}`);
  }

  /** "Log out other devices" — keeps the session making this request active. */
  revokeOtherSessions(): Observable<void> {
    return this.http.delete<void>(`${this.base}/sessions`);
  }
}
