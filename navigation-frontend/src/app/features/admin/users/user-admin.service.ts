import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  AdminUser,
  CreateUserPayload,
  RoleInfo,
  UpdateUserPayload,
} from './user-admin.models';

/** Talks to the Users & Roles admin endpoints (Phase 1B). */
@Injectable({ providedIn: 'root' })
export class UserAdminService {
  private readonly http = inject(HttpClient);
  private readonly usersUrl = `${environment.apiUrl}/api/v1/users`;
  private readonly rolesUrl = `${environment.apiUrl}/api/v1/roles`;

  listUsers(): Observable<AdminUser[]> {
    return this.http.get<AdminUser[]>(this.usersUrl);
  }

  listRoles(): Observable<RoleInfo[]> {
    return this.http.get<RoleInfo[]>(this.rolesUrl);
  }

  create(payload: CreateUserPayload): Observable<AdminUser> {
    return this.http.post<AdminUser>(this.usersUrl, payload);
  }

  update(id: string, payload: UpdateUserPayload): Observable<AdminUser> {
    return this.http.put<AdminUser>(`${this.usersUrl}/${id}`, payload);
  }

  setStatus(id: string, enabled: boolean): Observable<AdminUser> {
    return this.http.put<AdminUser>(`${this.usersUrl}/${id}/status`, { enabled });
  }

  resetPassword(id: string, newPassword: string): Observable<void> {
    return this.http.put<void>(`${this.usersUrl}/${id}/password`, { newPassword });
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.usersUrl}/${id}`);
  }
}
