import {
  HttpClient,
  HttpContext,
  HttpContextToken,
  HttpErrorResponse,
} from '@angular/common/http';
import { Injectable, Signal, computed, effect, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { AuthService } from './auth.service';
import { ConnectivityService } from './connectivity.service';
import { OFFLINE_QUEUE_STORE, QueuedRequest } from './offline-queue.store';

/**
 * Set on replayed requests so {@link offlineQueueInterceptor} never re-queues them. If the network
 * drops again mid-replay the request simply fails and stays in the queue for the next reconnect —
 * it is not enqueued a second time, so there is no duplication.
 */
export const SKIP_OFFLINE_QUEUE = new HttpContextToken<boolean>(() => false);

/** Coarse state the shell uses to show a syncing spinner / "Synchronisé" confirmation. */
export type SyncStatus = 'idle' | 'syncing' | 'synced' | 'error';

/** How long the transient "Synchronisé" confirmation stays visible before resetting to idle. */
const SYNCED_BANNER_MS = 4000;

/**
 * Durable, replay-once queue for mutating API requests made while the device is offline.
 *
 * GOVERNANCE: queued mutations are replayed through the normal `HttpClient` chain, so the auth
 * interceptor re-attaches a fresh token and the SERVER re-authorizes (RBAC) and audits every
 * replayed request. Offline mode bypasses no server-side control. Only requests that were captured
 * while `navigator.onLine === false` (i.e. never left the device) are queued, so a single replay
 * cannot double-apply. True idempotency for the ambiguous "sent but no response" timeout case would
 * need a server-side idempotency key and is intentionally out of scope here (documented follow-up).
 */
@Injectable({ providedIn: 'root' })
export class OfflineQueueService {
  private readonly store = inject(OFFLINE_QUEUE_STORE);
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly connectivity = inject(ConnectivityService);

  private readonly _pending = signal<QueuedRequest[]>([]);
  private readonly _status = signal<SyncStatus>('idle');
  private readonly _lastError = signal<string | null>(null);

  /** FIFO list of not-yet-synced mutations. */
  readonly pending: Signal<readonly QueuedRequest[]> = this._pending.asReadonly();
  /** Number of pending mutations — drives the toolbar badge. */
  readonly pendingCount = computed(() => this._pending().length);
  readonly status = this._status.asReadonly();
  readonly lastError = this._lastError.asReadonly();

  private wasOnline = this.connectivity.online();
  private currentUser = this.auth.user()?.username ?? null;
  private resetTimer?: ReturnType<typeof setTimeout>;

  constructor() {
    // Hydrate from storage, then flush anything left over from a previous session if we start online.
    void this.hydrateAndMaybeReplay();

    // Replay whenever connectivity is restored (offline -> online transition only).
    effect(() => {
      const online = this.connectivity.online();
      if (online && !this.wasOnline) {
        void this.replayAll();
      }
      this.wasOnline = online;
    });

    // GOVERNANCE: never replay one session's queued mutations under another identity. On any
    // identity change (logout -> null, or a different user signing in) drop the queue so replayed
    // requests are always attributed to the user who created them.
    effect(() => {
      const username = this.auth.user()?.username ?? null;
      if (username !== this.currentUser) {
        this.currentUser = username;
        void this.clear();
      }
    });
  }

  private async hydrateAndMaybeReplay(): Promise<void> {
    this._pending.set(await this.store.getAll());
    if (this.connectivity.online() && this._pending().length > 0) {
      void this.replayAll();
    }
  }

  /** Persist a mutating request captured while offline. Returns the stored record. */
  async enqueue(method: string, url: string, body: unknown): Promise<QueuedRequest> {
    const record: QueuedRequest = {
      id: typeof crypto !== 'undefined' && crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random()}`,
      method: method.toUpperCase(),
      url,
      body: body ?? null,
      enqueuedAt: Date.now(),
    };
    await this.store.add(record);
    this._pending.update((list) => [...list, record]);
    return record;
  }

  /**
   * Re-issue every queued request in FIFO order through `HttpClient` (so auth + server RBAC/audit
   * apply). Removes each on a 2xx.
   *
   * Failure policy:
   *  - status 0 (network dropped again / never delivered) → transient: stop the batch and keep the
   *    item plus everything after it, preserving FIFO; retried on the next reconnect.
   *  - status >= 400 (delivered, server rejected it — RBAC/validation) → will never succeed on a
   *    blind retry, so drop it (dead-letter) and surface the error, then continue so one poison
   *    record can't wedge the queue forever.
   */
  async replayAll(): Promise<void> {
    if (this._status() === 'syncing') {
      return; // already draining
    }
    if (!this.connectivity.online() || !this.auth.token || this._pending().length === 0) {
      return;
    }

    this._status.set('syncing');
    this._lastError.set(null);
    let failures = 0;

    for (const item of [...this._pending()]) {
      try {
        await firstValueFrom(
          this.http.request(item.method, item.url, {
            body: item.body,
            context: new HttpContext().set(SKIP_OFFLINE_QUEUE, true),
          }),
        );
        await this.store.remove(item.id);
        this._pending.update((list) => list.filter((r) => r.id !== item.id));
      } catch (err) {
        const status = err instanceof HttpErrorResponse ? err.status : 0;
        if (status === 0) {
          // Transient — keep FIFO intact and wait for the next reconnect.
          this._status.set('error');
          this._lastError.set('Synchronisation interrompue — nouvelle tentative à la reconnexion.');
          return;
        }
        // Permanent server rejection: drop and continue.
        failures++;
        await this.store.remove(item.id);
        this._pending.update((list) => list.filter((r) => r.id !== item.id));
        this._lastError.set(`Une modification hors ligne a été rejetée par le serveur (HTTP ${status}).`);
      }
    }

    if (failures > 0) {
      this._status.set('error');
    } else {
      this.flashSynced();
    }
  }

  /** Drop the entire queue (e.g. on logout). Does not replay. */
  async clear(): Promise<void> {
    await this.store.clear();
    this._pending.set([]);
    this._status.set('idle');
    this._lastError.set(null);
  }

  /** Briefly show a "Synchronisé" confirmation, then fall back to idle. */
  private flashSynced(): void {
    this._status.set('synced');
    if (this.resetTimer) {
      clearTimeout(this.resetTimer);
    }
    this.resetTimer = setTimeout(() => this._status.set('idle'), SYNCED_BANNER_MS);
  }
}
