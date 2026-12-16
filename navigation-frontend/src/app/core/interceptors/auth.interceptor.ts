import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

/**
 * Attaches the Bearer token to API calls and, on a 401, clears the session and routes to /login.
 * The login endpoint itself is skipped so a failed sign-in doesn't loop.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  // Both are pre-session: a 401 here (bad password, or a mistyped/expired TOTP code) must just
  // surface as a form error, never trigger the auto-logout/redirect below.
  const isAuthCall =
    req.url.includes('/api/v1/auth/login') || req.url.includes('/api/v1/auth/mfa/verify');
  const token = auth.token;

  const authReq =
    token && !isAuthCall
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req;

  return next(authReq).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && !isAuthCall) {
        auth.logout();
        router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
      }
      return throwError(() => err);
    }),
  );
};
