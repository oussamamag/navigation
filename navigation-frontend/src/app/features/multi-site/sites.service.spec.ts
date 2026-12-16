import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { SupervisionReport } from './multi-site.models';
import { SitesService } from './sites.service';

describe('SitesService', () => {
  let service: SitesService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [SitesService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SitesService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('requests the supervision roll-up', () => {
    const report: SupervisionReport = {
      rows: [
        {
          siteId: 's1',
          code: 'ALG',
          name: 'Alger',
          active: true,
          servicesCount: 3,
          agentsCount: 6,
          staffActive: 5,
          certificationsExpiringSoon: 2,
        },
      ],
      totals: {
        siteId: null,
        code: 'TOTAL',
        name: 'Tous les sites',
        active: true,
        servicesCount: 3,
        agentsCount: 6,
        staffActive: 5,
        certificationsExpiringSoon: 2,
      },
      expiryWindowDays: 30,
      generatedAt: '2026-07-16T10:00:00Z',
    };

    let received: SupervisionReport | undefined;
    service.supervision().subscribe((r) => (received = r));

    const req = http.expectOne('/api/v1/sites/supervision');
    expect(req.request.method).toBe('GET');
    req.flush(report);

    expect(received?.totals.servicesCount).toBe(3);
    expect(received?.rows.length).toBe(1);
  });

  it('POSTs a new site to the sites endpoint', () => {
    service
      .create({
        code: 'ORN',
        name: 'Oran',
        icaoCode: 'DAOO',
        city: 'Oran',
        country: 'Algerie',
        timezone: 'Africa/Algiers',
        active: true,
        latitude: 35.62,
        longitude: -0.62,
      })
      .subscribe();

    const req = http.expectOne('/api/v1/sites');
    expect(req.request.method).toBe('POST');
    expect(req.request.body.code).toBe('ORN');
    req.flush({});
  });

  it('DELETEs a site by id', () => {
    service.delete('abc').subscribe();
    const req = http.expectOne('/api/v1/sites/abc');
    expect(req.request.method).toBe('DELETE');
    req.flush(null);
  });
});
