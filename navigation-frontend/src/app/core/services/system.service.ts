import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { Ping } from '../models/ping.model';

/** Calls the backend system endpoints — used to prove the Phase-0 vertical slice. */
@Injectable({ providedIn: 'root' })
export class SystemService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1`;

  ping(): Observable<Ping> {
    return this.http.get<Ping>(`${this.base}/ping`);
  }
}
