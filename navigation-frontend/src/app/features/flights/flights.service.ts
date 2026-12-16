import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  FlightDetail,
  FlightEvent,
  FlightFilters,
  FlightPage,
  FlightPayload,
  FlightStatus,
  Reference,
} from './flights.models';

@Injectable({ providedIn: 'root' })
export class FlightsService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/api/v1`;

  search(filters: FlightFilters, page: number, size: number): Observable<FlightPage> {
    return this.http.get<FlightPage>(`${this.api}/flights`, { params: this.params(filters, page, size) });
  }

  get(id: string): Observable<FlightDetail> {
    return this.http.get<FlightDetail>(`${this.api}/flights/${id}`);
  }

  /** The day's movements (all flights scheduled to depart that date). */
  forDay(date: string): Observable<FlightPage> {
    const params = new HttpParams()
      .set('from', `${date}T00:00:00Z`)
      .set('to', `${date}T23:59:59Z`)
      .set('size', 200);
    return this.http.get<FlightPage>(`${this.api}/flights`, { params });
  }

  create(payload: FlightPayload): Observable<FlightDetail> {
    return this.http.post<FlightDetail>(`${this.api}/flights`, payload);
  }

  update(id: string, payload: FlightPayload): Observable<FlightDetail> {
    return this.http.put<FlightDetail>(`${this.api}/flights/${id}`, payload);
  }

  changeStatus(id: string, status: FlightStatus, note: string | null): Observable<FlightDetail> {
    return this.http.put<FlightDetail>(`${this.api}/flights/${id}/status`, { status, note });
  }

  addEvent(id: string, eventType: string, description: string | null): Observable<FlightEvent> {
    return this.http.post<FlightEvent>(`${this.api}/flights/${id}/events`, { eventType, description });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/flights/${id}`);
  }

  exportCsv(filters: FlightFilters): void {
    this.exportAs('export.csv', filters, 'flights.csv');
  }

  exportPdf(filters: FlightFilters): void {
    this.exportAs('export.pdf', filters, 'flights.pdf');
  }

  exportExcel(filters: FlightFilters): void {
    this.exportAs('export.xlsx', filters, 'flights.xlsx');
  }

  private exportAs(path: string, filters: FlightFilters, filename: string): void {
    this.http
      .get(`${this.api}/flights/${path}`, { params: this.params(filters, 0, 0), responseType: 'blob' })
      .subscribe((blob) => {
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = filename;
        a.click();
        URL.revokeObjectURL(url);
      });
  }

  airlines(): Observable<Reference[]> {
    return this.http.get<Reference[]>(`${this.api}/airlines`);
  }

  aircraftTypes(): Observable<Reference[]> {
    return this.http.get<Reference[]>(`${this.api}/aircraft-types`);
  }

  airports(): Observable<Reference[]> {
    return this.http.get<Reference[]>(`${this.api}/airports`);
  }

  private params(filters: FlightFilters, page: number, size: number): HttpParams {
    let p = new HttpParams();
    if (filters.flightNumber) p = p.set('flightNumber', filters.flightNumber);
    if (filters.status) p = p.set('status', filters.status);
    if (filters.airlineCode) p = p.set('airlineCode', filters.airlineCode);
    if (size > 0) p = p.set('page', page).set('size', size);
    return p;
  }
}
