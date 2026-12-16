import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { DashboardSummary } from './dashboard.models';

/**
 * Typed client for the consolidated dashboard endpoint. RBAC gating of individual KPIs happens
 * server-side (fields come back null when not entitled) — this service just carries the window and
 * optional site scope.
 */
@Injectable({ providedIn: 'root' })
export class DashboardService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/dashboard`;

  summary(
    siteId: string | null,
    from: string | null,
    to: string | null,
  ): Observable<DashboardSummary> {
    let params = new HttpParams();
    if (siteId) params = params.set('siteId', siteId);
    if (from) params = params.set('from', from);
    if (to) params = params.set('to', to);
    return this.http.get<DashboardSummary>(`${this.base}/summary`, { params });
  }
}
