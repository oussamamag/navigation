import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuditPage } from './audit.models';

@Injectable({ providedIn: 'root' })
export class AuditService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/audit`;

  search(actor: string, action: string, page: number, size: number): Observable<AuditPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (actor) params = params.set('actor', actor);
    if (action) params = params.set('action', action);
    return this.http.get<AuditPage>(this.base, { params });
  }
}
