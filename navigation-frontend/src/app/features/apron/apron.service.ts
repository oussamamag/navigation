import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  ApronCategory,
  ApronLogEntry,
  ApronLogPage,
  ApronLogPayload,
  CoordinationStatus,
  RoutePayload,
} from './apron.models';

@Injectable({ providedIn: 'root' })
export class ApronService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/apron`;

  list(date: string, category: ApronCategory | ''): Observable<ApronLogPage> {
    let p = new HttpParams();
    if (date) p = p.set('date', date);
    if (category) p = p.set('category', category);
    return this.http.get<ApronLogPage>(`${this.base}/log`, { params: p });
  }

  create(payload: ApronLogPayload): Observable<ApronLogEntry> {
    return this.http.post<ApronLogEntry>(`${this.base}/log`, payload);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/log/${id}`);
  }

  // --- inter-service coordination routing (SPEC §8.2) -----------------------

  route(id: string, payload: RoutePayload): Observable<ApronLogEntry> {
    return this.http.post<ApronLogEntry>(`${this.base}/log/${id}/coordination/route`, payload);
  }

  acknowledge(id: string): Observable<ApronLogEntry> {
    return this.http.post<ApronLogEntry>(`${this.base}/log/${id}/coordination/acknowledge`, {});
  }

  resolve(id: string): Observable<ApronLogEntry> {
    return this.http.post<ApronLogEntry>(`${this.base}/log/${id}/coordination/resolve`, {});
  }

  reject(id: string, reason: string): Observable<ApronLogEntry> {
    return this.http.post<ApronLogEntry>(`${this.base}/log/${id}/coordination/reject`, { reason });
  }

  /** "My coordination inbox": entries routed to a service I hold a role for. */
  inbox(status: CoordinationStatus | ''): Observable<ApronLogPage> {
    let p = new HttpParams();
    if (status) p = p.set('status', status);
    return this.http.get<ApronLogPage>(`${this.base}/coordination/inbox`, { params: p });
  }

  report(date: string): void {
    this.downloadReport('report.csv', date, 'csv');
  }

  reportPdf(date: string): void {
    this.downloadReport('report.pdf', date, 'pdf');
  }

  reportExcel(date: string): void {
    this.downloadReport('report.xlsx', date, 'xlsx');
  }

  private downloadReport(path: string, date: string, extension: string): void {
    let p = new HttpParams();
    if (date) p = p.set('date', date);
    this.http.get(`${this.base}/${path}`, { params: p, responseType: 'blob' }).subscribe((blob) => {
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `rapport-piste-${date || 'jour'}.${extension}`;
      a.click();
      URL.revokeObjectURL(url);
    });
  }
}
