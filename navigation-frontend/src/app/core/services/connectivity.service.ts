import { DestroyRef, Injectable, NgZone, computed, inject, signal } from '@angular/core';

/**
 * Tracks browser connectivity as a signal, seeded from `navigator.onLine` and updated on the
 * window `online` / `offline` events. Listeners run inside the Angular zone so signal-driven
 * views (the offline banner in the shell) repaint immediately.
 *
 * Note: `navigator.onLine === false` is authoritative ("definitely offline" — no radio/interface),
 * whereas `true` only means an interface is up, not that the API is reachable. The offline write
 * queue relies only on the authoritative `false` case, so it never queues a request that might
 * actually have reached the server.
 */
@Injectable({ providedIn: 'root' })
export class ConnectivityService {
  private readonly zone = inject(NgZone);
  private readonly destroyRef = inject(DestroyRef);

  private readonly _online = signal(typeof navigator === 'undefined' ? true : navigator.onLine);

  /** True when the browser reports a network connection. */
  readonly online = this._online.asReadonly();
  /** Convenience inverse for template guards. */
  readonly offline = computed(() => !this._online());

  constructor() {
    if (typeof window === 'undefined') {
      return;
    }
    const onOnline = () => this.zone.run(() => this._online.set(true));
    const onOffline = () => this.zone.run(() => this._online.set(false));
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    this.destroyRef.onDestroy(() => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    });
  }
}
