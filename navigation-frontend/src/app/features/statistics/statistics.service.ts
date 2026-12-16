import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { StatisticsOverview } from './statistics.models';

@Injectable({ providedIn: 'root' })
export class StatisticsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/statistics`;

  overview(from: string | null, to: string | null): Observable<StatisticsOverview> {
    return this.http.get<StatisticsOverview>(`${this.base}/overview`, { params: this.range(from, to) });
  }

  exportCsv(from: string | null, to: string | null): void {
    this.download('export.csv', from, to, 'statistics.csv');
  }

  exportPdf(from: string | null, to: string | null): void {
    this.download('export.pdf', from, to, 'statistics.pdf');
  }

  exportExcel(from: string | null, to: string | null): void {
    this.download('export.xlsx', from, to, 'statistics.xlsx');
  }

  private download(path: string, from: string | null, to: string | null, filename: string): void {
    this.http
      .get(`${this.base}/${path}`, { params: this.range(from, to), responseType: 'blob' })
      .subscribe((blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        a.click();
        URL.revokeObjectURL(url);
      });
  }

  private range(from: string | null, to: string | null): HttpParams {
    let p = new HttpParams();
    if (from) p = p.set('from', `${from}T00:00:00Z`);
    if (to) p = p.set('to', `${to}T23:59:59Z`);
    return p;
  }
}
