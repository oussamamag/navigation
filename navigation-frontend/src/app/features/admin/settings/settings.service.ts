import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  AlertSettings,
  AnomalySettings,
  UpdateWebhookSettings,
  WebhookSettings,
} from './settings.models';

/**
 * Admin-editable alert and statistical anomaly-detection thresholds (SPEC §3.11/§9.3
 * "configuration des alertes" + "gestion des seuils statistiques"). Both used to be fixed in
 * application.yml; they are now DB-backed and editable here. Backend enforces ADMIN:READ/UPDATE
 * server-side; this guard is cosmetic only.
 */
@Injectable({ providedIn: 'root' })
export class AdminSettingsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/admin/settings`;

  getAlertSettings(): Observable<AlertSettings> {
    return this.http.get<AlertSettings>(`${this.base}/alerts`);
  }

  updateAlertSettings(payload: AlertSettings): Observable<AlertSettings> {
    return this.http.put<AlertSettings>(`${this.base}/alerts`, payload);
  }

  getAnomalySettings(): Observable<AnomalySettings> {
    return this.http.get<AnomalySettings>(`${this.base}/anomaly-detection`);
  }

  updateAnomalySettings(payload: AnomalySettings): Observable<AnomalySettings> {
    return this.http.put<AnomalySettings>(`${this.base}/anomaly-detection`, payload);
  }

  getWebhookSettings(): Observable<WebhookSettings> {
    return this.http.get<WebhookSettings>(`${this.base}/webhook`);
  }

  updateWebhookSettings(payload: UpdateWebhookSettings): Observable<WebhookSettings> {
    return this.http.put<WebhookSettings>(`${this.base}/webhook`, payload);
  }
}
