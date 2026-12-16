import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  DelayRiskForecast,
  ForecastRequest,
  PredictionRun,
  TrafficForecast,
} from './predictions.models';

/** Typed client for the advisory-prediction API (SPEC §3.10 / §6.2). */
@Injectable({ providedIn: 'root' })
export class PredictionsService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/predictions`;

  traffic(req: ForecastRequest): Observable<TrafficForecast> {
    return this.http.post<TrafficForecast>(`${this.base}/traffic`, this.body(req));
  }

  delayRisk(req: ForecastRequest): Observable<DelayRiskForecast> {
    return this.http.post<DelayRiskForecast>(`${this.base}/delay-risk`, this.body(req));
  }

  runs(limit = 20): Observable<PredictionRun[]> {
    return this.http.get<PredictionRun[]>(`${this.base}/runs`, {
      params: new HttpParams().set('limit', limit),
    });
  }

  /** Drop empty optional filters so the server applies its defaults. */
  private body(req: ForecastRequest): ForecastRequest {
    return {
      horizonDays: req.horizonDays,
      lookbackDays: req.lookbackDays,
      airlineCode: req.airlineCode?.trim() || null,
      airportCode: req.airportCode?.trim() || null,
    };
  }
}
