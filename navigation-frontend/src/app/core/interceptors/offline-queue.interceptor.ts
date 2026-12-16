import { HttpHeaders, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, map } from 'rxjs';
import { OfflineQueueService, SKIP_OFFLINE_QUEUE } from '../services/offline-queue.service';

const MUTATING = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

/**
 * Degraded-network write buffer.
 *
 * When the device is *definitively* offline (`navigator.onLine === false` — no interface, so the
 * request provably never left the machine) a mutating API call is captured in the durable queue and
 * a synthetic **202 Accepted** is returned so the caller sees a success-ish result and the UI can
 * say "enregistré hors ligne, sera synchronisé". Because the request never reached the server,
 * replaying it once on reconnect cannot double-apply.
 *
 * This interceptor is registered BEFORE the auth interceptor so its offline short-circuit returns
 * without ever attaching a token (nothing sensitive is persisted). On replay the request is
 * re-issued through the full chain, so the auth interceptor re-attaches a fresh token and the
 * server re-authorizes (RBAC) + audits it — offline mode bypasses no server-side control.
 *
 * Pass-through cases (untouched): any request when online, all GETs (the service worker's
 * `dataGroups` handle their offline caching), `/api/v1/auth/**`, non-API URLs, and replayed
 * requests (flagged via {@link SKIP_OFFLINE_QUEUE}).
 */
export const offlineQueueInterceptor: HttpInterceptorFn = (req, next) => {
  if (req.context.get(SKIP_OFFLINE_QUEUE)) {
    return next(req);
  }

  const isApi = req.url.includes('/api/v1/');
  const isAuth = req.url.includes('/api/v1/auth/');
  const isMutating = MUTATING.has(req.method.toUpperCase());
  const definitivelyOffline = typeof navigator !== 'undefined' && navigator.onLine === false;

  if (!isApi || isAuth || !isMutating || !definitivelyOffline) {
    return next(req);
  }

  const queue = inject(OfflineQueueService);
  return from(queue.enqueue(req.method, req.urlWithParams, req.body)).pipe(
    map(
      () =>
        new HttpResponse({
          status: 202,
          statusText: 'Accepted (offline queued)',
          url: req.urlWithParams,
          headers: new HttpHeaders({ 'X-Offline-Queued': 'true' }),
          body: { queued: true, offline: true },
        }),
    ),
  );
};
