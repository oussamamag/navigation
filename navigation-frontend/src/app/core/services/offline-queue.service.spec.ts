import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { AuthUser } from '../models/auth.model';
import { AuthService } from './auth.service';
import { ConnectivityService } from './connectivity.service';
import { OfflineQueueService } from './offline-queue.service';
import { InMemoryQueueStore, OFFLINE_QUEUE_STORE } from './offline-queue.store';

/** Let all queued microtasks (promise resolutions inside replayAll) settle. */
const drain = () => new Promise<void>((r) => setTimeout(r, 0));

describe('OfflineQueueService', () => {
  let service: OfflineQueueService;
  let http: HttpTestingController;
  let store: InMemoryQueueStore;
  const online = signal(true);
  const user = signal<AuthUser | null>({
    username: 'alice',
    email: 'a@navigation',
    roles: [],
    permissions: [],
  });

  beforeEach(() => {
    online.set(true);
    user.set({ username: 'alice', email: 'a@navigation', roles: [], permissions: [] });
    store = new InMemoryQueueStore();

    TestBed.configureTestingModule({
      providers: [
        OfflineQueueService,
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: OFFLINE_QUEUE_STORE, useValue: store },
        { provide: ConnectivityService, useValue: { online } },
        { provide: AuthService, useValue: { token: 'the-secret-token', user } },
      ],
    });
    service = TestBed.inject(OfflineQueueService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('persists an enqueued mutation and reflects it in the pending count', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'A' });

    expect(service.pendingCount()).toBe(1);
    const rows = await store.getAll();
    expect(rows.length).toBe(1);
    expect(rows[0].method).toBe('POST');
    expect(rows[0].url).toBe('/api/v1/agents');
    expect(rows[0].body).toEqual({ name: 'A' });
  });

  it('never persists the auth token / Authorization header in the stored record', async () => {
    await service.enqueue('PUT', '/api/v1/agents/1', { name: 'B' });

    const [record] = await store.getAll();
    const keys = Object.keys(record);
    expect(keys.sort()).toEqual(['body', 'enqueuedAt', 'id', 'method', 'url']);
    const serialised = JSON.stringify(record).toLowerCase();
    expect(serialised).not.toContain('the-secret-token');
    expect(serialised).not.toContain('authorization');
  });

  it('replays queued mutations in FIFO order and clears each on success', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'first' });
    await service.enqueue('DELETE', '/api/v1/agents/1', null);
    expect(service.pendingCount()).toBe(2);

    const replay = service.replayAll();

    await drain();
    const r1 = http.expectOne('/api/v1/agents');
    expect(r1.request.method).toBe('POST');
    expect(r1.request.body).toEqual({ name: 'first' });
    r1.flush({});

    await drain();
    const r2 = http.expectOne('/api/v1/agents/1');
    expect(r2.request.method).toBe('DELETE');
    r2.flush({});

    await replay;
    expect(service.pendingCount()).toBe(0);
    expect(await store.getAll()).toEqual([]);
    expect(service.status()).toBe('synced');
  });

  it('does not replay while offline or without a token', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'x' });

    online.set(false);
    await service.replayAll();
    http.expectNone('/api/v1/agents');
    expect(service.pendingCount()).toBe(1);
  });

  it('drops a server-rejected mutation (4xx) and continues the batch', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'bad' });
    await service.enqueue('POST', '/api/v1/agents', { name: 'good' });

    const replay = service.replayAll();

    await drain();
    http.expectOne('/api/v1/agents').flush(
      { message: 'validation' },
      { status: 400, statusText: 'Bad Request' },
    );

    await drain();
    http.expectOne('/api/v1/agents').flush({});

    await replay;
    expect(service.pendingCount()).toBe(0);
    expect(service.status()).toBe('error');
    expect(service.lastError()).toContain('400');
  });

  it('stops the batch and keeps records on a transient network error (status 0)', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'first' });
    await service.enqueue('POST', '/api/v1/agents', { name: 'second' });

    const replay = service.replayAll();

    await drain();
    http.expectOne('/api/v1/agents').error(new ProgressEvent('offline'));

    await replay;
    // First record kept (never delivered), and the second was never attempted → both remain.
    expect(service.pendingCount()).toBe(2);
    expect(service.status()).toBe('error');
    http.expectNone('/api/v1/agents');
  });

  it('clear() empties the queue without replaying', async () => {
    await service.enqueue('POST', '/api/v1/agents', { name: 'x' });
    await service.clear();

    expect(service.pendingCount()).toBe(0);
    expect(await store.getAll()).toEqual([]);
    http.expectNone('/api/v1/agents');
  });
});
