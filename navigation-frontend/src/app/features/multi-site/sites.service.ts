import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Site, SitePayload, SupervisionReport } from './multi-site.models';

/** Typed client for the sites CRUD + multi-site supervision endpoints (SITES:* permissions). */
@Injectable({ providedIn: 'root' })
export class SitesService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/sites`;

  supervision(): Observable<SupervisionReport> {
    return this.http.get<SupervisionReport>(`${this.base}/supervision`);
  }

  list(): Observable<Site[]> {
    return this.http.get<Site[]>(this.base);
  }

  get(id: string): Observable<Site> {
    return this.http.get<Site>(`${this.base}/${id}`);
  }

  create(payload: SitePayload): Observable<Site> {
    return this.http.post<Site>(this.base, payload);
  }

  update(id: string, payload: SitePayload): Observable<Site> {
    return this.http.put<Site>(`${this.base}/${id}`, payload);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/${id}`);
  }
}
