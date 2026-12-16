import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Anomaly, AnomalyPage, AnomalyReviewStatus } from './anomalies.models';

@Injectable({ providedIn: 'root' })
export class AnomaliesService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/anomalies`;

  list(status: AnomalyReviewStatus | ''): Observable<AnomalyPage> {
    let p = new HttpParams().set('size', 200);
    if (status) p = p.set('status', status);
    return this.http.get<AnomalyPage>(this.base, { params: p });
  }

  count(): Observable<{ new: number }> {
    return this.http.get<{ new: number }>(`${this.base}/count`);
  }

  confirm(id: string, comment: string): Observable<Anomaly> {
    return this.http.put<Anomaly>(`${this.base}/${id}/confirm`, { comment: comment || null });
  }

  dismiss(id: string, comment: string): Observable<Anomaly> {
    return this.http.put<Anomaly>(`${this.base}/${id}/dismiss`, { comment });
  }

  refresh(): Observable<{ created: number }> {
    return this.http.post<{ created: number }>(`${this.base}/refresh`, {});
  }
}
