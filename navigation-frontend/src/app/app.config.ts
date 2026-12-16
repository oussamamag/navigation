import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideZoneChangeDetection, isDevMode } from '@angular/core';
import { provideAnimationsAsync } from '@angular/platform-browser/animations/async';
import { provideRouter } from '@angular/router';
import { authInterceptor } from './core/interceptors/auth.interceptor';
import { offlineQueueInterceptor } from './core/interceptors/offline-queue.interceptor';
import { routes } from './app.routes';
import { provideServiceWorker } from '@angular/service-worker';

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes),
    // Interceptor ORDER matters. offlineQueueInterceptor runs FIRST (outermost): when the device is
    // definitively offline it short-circuits a mutating call into the queue and returns a synthetic
    // 202 WITHOUT calling `next`, so the auth interceptor never runs and no token is attached to the
    // stored record. When online it delegates to `next`, so the auth interceptor still adds the
    // Bearer token. Replayed requests are re-issued through this same chain (see OfflineQueueService),
    // so they too pick up a fresh token and are re-authorized + audited server-side.
    provideHttpClient(withInterceptors([offlineQueueInterceptor, authInterceptor])),
    provideAnimationsAsync(),
    // Degraded-network read cache: ngsw-config.json `dataGroups` uses the 'freshness' strategy
    // (network-first, short timeout, cache fallback) so operational read screens still render while
    // offline. SECURITY: cached GET payloads live in the browser Cache Storage (no tokens, no
    // mutations, auth endpoints excluded); AuthService.logout() purges them on sign-out.
    provideServiceWorker('ngsw-worker.js', {
      enabled: !isDevMode(),
      registrationStrategy: 'registerWhenStable:30000',
    }),
  ],
};
