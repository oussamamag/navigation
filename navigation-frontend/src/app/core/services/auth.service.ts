import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  AuthUser,
  LoginRequest,
  LoginResponse,
  MfaVerifyRequest,
  TokenResponse,
} from '../models/auth.model';

const TOKEN_KEY = 'navigation.token';
const USER_KEY = 'navigation.user';

/**
 * Holds the auth session (JWT + current user) in a signal, persisted to localStorage so a refresh
 * keeps the user signed in. RBAC here is cosmetic (hide/show) — the backend is the real gate.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/auth`;

  private readonly _user = signal<AuthUser | null>(this.restoreUser());
  readonly user = this._user.asReadonly();
  readonly isAuthenticated = computed(() => this._user() !== null && this.token !== null);

  get token(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  /**
   * Step 1: username + password. Returns either a real token (status AUTHENTICATED — session
   * is stored immediately, same as before) or an MFA challenge (status MFA_REQUIRED, SPEC §9.1) —
   * the caller must then collect a 6-digit TOTP code and call {@link verifyMfa}.
   */
  login(credentials: LoginRequest): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.base}/login`, credentials).pipe(
      tap((res) => {
        if (res.status === 'AUTHENTICATED' && res.token) {
          this.storeSession(res.token);
        }
      }),
    );
  }

  /** Step 2 of an MFA login: exchange the challenge token + TOTP code for a real session. */
  verifyMfa(request: MfaVerifyRequest): Observable<TokenResponse> {
    return this.http.post<TokenResponse>(`${this.base}/mfa/verify`, request).pipe(
      tap((res) => this.storeSession(res)),
    );
  }

  private storeSession(res: TokenResponse): void {
    localStorage.setItem(TOKEN_KEY, res.accessToken);
    localStorage.setItem(USER_KEY, JSON.stringify(res.user));
    this._user.set(res.user);
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    this._user.set(null);
    // Offline read cache is purged on sign-out so cached operational data does not persist in the
    // browser across sessions (the offline write queue is cleared separately by OfflineQueueService,
    // which reacts to this user change — see its identity-change effect).
    void this.clearApiCaches();
  }

  /** Delete the service worker's data (read) caches. Best-effort; app-shell caches are kept so the
   * app still boots offline. */
  private async clearApiCaches(): Promise<void> {
    if (typeof caches === 'undefined') {
      return;
    }
    try {
      const keys = await caches.keys();
      await Promise.all(
        keys
          .filter((k) => k.toLowerCase().includes('ngsw') && k.toLowerCase().includes('data'))
          .map((k) => caches.delete(k)),
      );
    } catch {
      // Cache Storage may be unavailable (private mode / no SW); ignore.
    }
  }

  /** Cosmetic permission check for the UI. Supports the '*' and 'MODULE:ADMIN' wildcards. */
  hasPermission(code: string): boolean {
    const perms = this._user()?.permissions ?? [];
    if (perms.includes('*') || perms.includes(code)) {
      return true;
    }
    const module = code.split(':')[0];
    return perms.includes(`${module}:ADMIN`);
  }

  /** Cosmetic role check for the UI (e.g. "is this apron coordination routed to my role?"). */
  hasRole(code: string): boolean {
    return (this._user()?.roles ?? []).includes(code);
  }

  private restoreUser(): AuthUser | null {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as AuthUser;
    } catch {
      return null;
    }
  }
}
