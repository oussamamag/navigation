import { InjectionToken } from '@angular/core';

/**
 * A single mutating HTTP request captured while the device was offline.
 *
 * SECURITY: we deliberately DO NOT persist the Authorization header / bearer token here.
 * The token is re-attached from AuthService by the auth interceptor at replay time, so a
 * stale/leaked token never sits in IndexedDB, and the server re-authorizes (RBAC) and audits
 * the request when it is actually replayed.
 */
export interface QueuedRequest {
  /** Client-generated id (stable across reload) used as the IndexedDB key. */
  readonly id: string;
  readonly method: string;
  readonly url: string;
  /** Serialisable request body (already plain JSON — no Blob/FormData support here). */
  readonly body: unknown;
  /** Epoch millis; drives FIFO replay ordering. */
  readonly enqueuedAt: number;
}

/**
 * Minimal persistence contract for the offline queue. Abstracted so the service can run on
 * native IndexedDB in the browser and on a deterministic in-memory store in unit tests /
 * non-browser (SSR) contexts, without pulling in a polyfill dependency.
 */
export interface OfflineQueueStore {
  /** All queued records, sorted FIFO (oldest enqueuedAt first). */
  getAll(): Promise<QueuedRequest[]>;
  add(record: QueuedRequest): Promise<void>;
  remove(id: string): Promise<void>;
  clear(): Promise<void>;
}

const DB_NAME = 'navigation-offline';
const DB_VERSION = 1;
const STORE_NAME = 'mutation-queue';

/** IndexedDB-backed store — the production implementation. */
export class IndexedDbQueueStore implements OfflineQueueStore {
  private dbPromise?: Promise<IDBDatabase>;

  private open(): Promise<IDBDatabase> {
    if (!this.dbPromise) {
      this.dbPromise = new Promise<IDBDatabase>((resolve, reject) => {
        const request = indexedDB.open(DB_NAME, DB_VERSION);
        request.onupgradeneeded = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains(STORE_NAME)) {
            db.createObjectStore(STORE_NAME, { keyPath: 'id' });
          }
        };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => reject(request.error);
      });
    }
    return this.dbPromise;
  }

  private async tx<T>(mode: IDBTransactionMode, work: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
    const db = await this.open();
    return new Promise<T>((resolve, reject) => {
      const transaction = db.transaction(STORE_NAME, mode);
      const request = work(transaction.objectStore(STORE_NAME));
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

  async getAll(): Promise<QueuedRequest[]> {
    const rows = await this.tx<QueuedRequest[]>('readonly', (store) => store.getAll());
    return rows.sort((a, b) => a.enqueuedAt - b.enqueuedAt);
  }

  async add(record: QueuedRequest): Promise<void> {
    await this.tx('readwrite', (store) => store.put(record));
  }

  async remove(id: string): Promise<void> {
    await this.tx('readwrite', (store) => store.delete(id));
  }

  async clear(): Promise<void> {
    await this.tx('readwrite', (store) => store.clear());
  }
}

/** In-memory fallback — used in tests and when IndexedDB is unavailable (e.g. SSR). */
export class InMemoryQueueStore implements OfflineQueueStore {
  private readonly rows = new Map<string, QueuedRequest>();

  getAll(): Promise<QueuedRequest[]> {
    return Promise.resolve([...this.rows.values()].sort((a, b) => a.enqueuedAt - b.enqueuedAt));
  }

  add(record: QueuedRequest): Promise<void> {
    this.rows.set(record.id, record);
    return Promise.resolve();
  }

  remove(id: string): Promise<void> {
    this.rows.delete(id);
    return Promise.resolve();
  }

  clear(): Promise<void> {
    this.rows.clear();
    return Promise.resolve();
  }
}

/**
 * DI token for the queue's persistence layer. Defaults to IndexedDB in the browser and an
 * in-memory store otherwise; tests override it with {@link InMemoryQueueStore}.
 */
export const OFFLINE_QUEUE_STORE = new InjectionToken<OfflineQueueStore>('OFFLINE_QUEUE_STORE', {
  providedIn: 'root',
  factory: () =>
    typeof indexedDB !== 'undefined' ? new IndexedDbQueueStore() : new InMemoryQueueStore(),
});
