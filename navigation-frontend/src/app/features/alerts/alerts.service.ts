import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Alert, AlertPage, AlertStatus } from './alerts.models';

@Injectable({ providedIn: 'root' })
export class AlertsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/alerts`;

  list(status: AlertStatus | ''): Observable<AlertPage> {
    let p = new HttpParams().set('size', 200);
    if (status) p = p.set('status', status);
    return this.http.get<AlertPage>(this.base, { params: p });
  }

  count(): Observable<{ open: number }> {
    return this.http.get<{ open: number }>(`${this.base}/count`);
  }

  acknowledge(id: string): Observable<Alert> {
    return this.http.put<Alert>(`${this.base}/${id}/acknowledge`, {});
  }

  refresh(): Observable<{ created: number }> {
    return this.http.post<{ created: number }>(`${this.base}/refresh`, {});
  }
}
