import { HttpClient, HttpResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../services/auth.service';
import { ConnectivityService } from '../services/connectivity.service';
import { OfflineQueueService } from '../services/offline-queue.service';
import { InMemoryQueueStore, OFFLINE_QUEUE_STORE } from '../services/offline-queue.store';
import { offlineQueueInterceptor } from './offline-queue.interceptor';

function setOnline(value: boolean): void {
  Object.defineProperty(navigator, 'onLine', { configurable: true, get: () => value });
}

describe('offlineQueueInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;
  let queue: OfflineQueueService;

  beforeEach(() => {
    setOnline(true);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([offlineQueueInterceptor])),
        provideHttpClientTesting(),
        { provide: OFFLINE_QUEUE_STORE, useValue: new InMemoryQueueStore() },
        { provide: ConnectivityService, useValue: { online: signal(true) } },
        { provide: AuthService, useValue: { token: 'tok', user: signal(null) } },
      ],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
    queue = TestBed.inject(OfflineQueueService);
  });

  afterEach(() => {
    httpTesting.verify();
    setOnline(true);
  });

  it('queues a mutating call and returns a synthetic 202 when definitively offline', async () => {
    setOnline(false);

    const res = await firstValueFrom(
      http.post('/api/v1/agents', { name: 'A' }, { observe: 'response' }),
    );

    httpTesting.expectNone('/api/v1/agents'); // never hit the network
    expect(res).toBeInstanceOf(HttpResponse);
    expect(res.status).toBe(202);
    expect(res.headers.get('X-Offline-Queued')).toBe('true');
    expect(res.body).toEqual({ queued: true, offline: true });
    expect(queue.pendingCount()).toBe(1);
  });

  it('passes a mutating call through untouched when online', () => {
    setOnline(true);
    http.post('/api/v1/agents', { name: 'A' }).subscribe();

    const req = httpTesting.expectOne('/api/v1/agents');
    expect(req.request.method).toBe('POST');
    req.flush({});
    expect(queue.pendingCount()).toBe(0);
  });

  it('always passes GET requests through, even offline (service worker handles read caching)', () => {
    setOnline(false);
    http.get('/api/v1/agents').subscribe();

    const req = httpTesting.expectOne('/api/v1/agents');
    expect(req.request.method).toBe('GET');
    req.flush([]);
    expect(queue.pendingCount()).toBe(0);
  });

  it('never queues auth endpoints, even offline', () => {
    setOnline(false);
    http.post('/api/v1/auth/login', { username: 'u', password: 'p' }).subscribe({
      error: () => undefined,
    });

    const req = httpTesting.expectOne('/api/v1/auth/login');
    expect(req.request.method).toBe('POST');
    req.flush({});
    expect(queue.pendingCount()).toBe(0);
  });
});
