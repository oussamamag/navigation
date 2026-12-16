import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DashboardSummary } from './dashboard.models';
import { DashboardService } from './dashboard.service';

describe('DashboardService', () => {
  let service: DashboardService;
  let http: HttpTestingController;

  const sample: DashboardSummary = {
    generatedAt: '2026-07-16T10:00:00Z',
    from: null,
    to: null,
    site: null,
    workforceSiteScoped: false,
    traffic: {
      totalFlights: 100,
      delayed: 10,
      cancelled: 5,
      onTime: 85,
      delayRatePct: 10,
      cancellationRatePct: 5,
      onTimeRatePct: 85,
      distinctAirlines: 7,
      siteScoped: false,
      byStatus: [{ label: 'SCHEDULED', count: 80 }],
      byAircraftType: [{ label: 'A320', count: 40 }],
      monthly: [{ label: '2026-07', count: 60 }],
      byHour: [{ label: '08', count: 12 }],
    },
    documentsCount: 42,
    openAlerts: 3,
    openAnomalies: 4,
    agentsCount: 20,
    certificationsExpiringSoon: 9,
    expiryWindowDays: 30,
    notifications: [],
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [DashboardService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(DashboardService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests the global summary with no query params when unscoped', () => {
    let received: DashboardSummary | undefined;
    service.summary(null, null, null).subscribe((s) => (received = s));

    const req = http.expectOne('/api/v1/dashboard/summary');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.keys().length).toBe(0);
    req.flush(sample);

    expect(received?.traffic.totalFlights).toBe(100);
    expect(received?.documentsCount).toBe(42);
  });

  it('passes siteId + window as query params when scoped', () => {
    service
      .summary('site-1', '2026-06-01T00:00:00Z', '2026-07-01T00:00:00Z')
      .subscribe();

    const req = http.expectOne(
      (r) => r.url === '/api/v1/dashboard/summary' && r.params.get('siteId') === 'site-1',
    );
    expect(req.request.params.get('from')).toBe('2026-06-01T00:00:00Z');
    expect(req.request.params.get('to')).toBe('2026-07-01T00:00:00Z');
    req.flush(sample);
  });

  it('carries null KPI fields through untouched (server-side RBAC gating)', () => {
    let received: DashboardSummary | undefined;
    service.summary(null, null, null).subscribe((s) => (received = s));

    const req = http.expectOne('/api/v1/dashboard/summary');
    req.flush({ ...sample, openAlerts: null, agentsCount: null });

    expect(received?.openAlerts).toBeNull();
    expect(received?.agentsCount).toBeNull();
    expect(received?.documentsCount).toBe(42);
  });
});
