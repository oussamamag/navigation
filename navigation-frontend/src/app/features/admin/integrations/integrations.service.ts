import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { ExportFilters, ImportReport, LdapStatus } from './integrations.models';

/** HTTP client for external integrations: flights import/export + LDAP status (Phase 3E). */
@Injectable({ providedIn: 'root' })
export class IntegrationsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/integrations`;

  /** Import from a pasted/loaded JSON payload (array of rows, or an object with a `rows` array). */
  importJson(payload: string): Observable<ImportReport> {
    const parsed = JSON.parse(payload);
    const body = Array.isArray(parsed) ? { rows: parsed } : parsed;
    return this.http.post<ImportReport>(`${this.base}/flights/import`, body);
  }

  /** Import from raw CSV text (header-driven). */
  importCsv(csv: string): Observable<ImportReport> {
    return this.http.post<ImportReport>(`${this.base}/flights/import/csv`, csv, {
      headers: new HttpHeaders({ 'Content-Type': 'text/csv' }),
    });
  }

  /** Import from an Excel .xlsx workbook (first sheet, header-driven — same columns as CSV). */
  importXlsx(file: Blob): Observable<ImportReport> {
    return this.http.post<ImportReport>(`${this.base}/flights/import/xlsx`, file, {
      headers: new HttpHeaders({
        'Content-Type': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      }),
    });
  }

  exportJson(filters: ExportFilters): void {
    this.http
      .get(`${this.base}/flights/export.json`, {
        params: this.params(filters),
        responseType: 'blob',
      })
      .subscribe((blob) => this.download(blob, 'flights-export.json'));
  }

  exportCsv(filters: ExportFilters): void {
    this.http
      .get(`${this.base}/flights/export.csv`, {
        params: this.params(filters),
        responseType: 'blob',
      })
      .subscribe((blob) => this.download(blob, 'flights-export.csv'));
  }

  exportXlsx(filters: ExportFilters): void {
    this.http
      .get(`${this.base}/flights/export.xlsx`, {
        params: this.params(filters),
        responseType: 'blob',
      })
      .subscribe((blob) => this.download(blob, 'flights-export.xlsx'));
  }

  ldapStatus(): Observable<LdapStatus> {
    return this.http.get<LdapStatus>(`${this.base}/ldap`);
  }

  private params(filters: ExportFilters): HttpParams {
    let p = new HttpParams();
    if (filters.flightNumber) p = p.set('flightNumber', filters.flightNumber);
    if (filters.status) p = p.set('status', filters.status);
    if (filters.airlineCode) p = p.set('airlineCode', filters.airlineCode);
    if (filters.from) p = p.set('from', filters.from);
    if (filters.to) p = p.set('to', filters.to);
    return p;
  }

  private download(blob: Blob, filename: string): void {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  }
}
