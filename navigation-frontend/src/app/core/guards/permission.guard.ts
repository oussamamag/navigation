import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

/**
 * Cosmetic route guard: keeps users who lack a permission out of a feature route. The backend
 * `@PreAuthorize` remains the real gate (SPEC §6.1) — this only avoids showing a screen that would
 * 403 on every call. Usage: `canActivate: [permissionGuard('STATISTICS:READ')]`.
 */
export function permissionGuard(permission: string): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (auth.hasPermission(permission)) {
      return true;
    }
    return router.createUrlTree(['/dashboard']);
  };
}
