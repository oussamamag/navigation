import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../../environments/environment';
import {
  CategoryEntry,
  CertificationTypeEntry,
  CreateCategoryPayload,
  CreateCertificationTypePayload,
  UpdateCategoryPayload,
  UpdateCertificationTypePayload,
} from './reference-data.models';

/**
 * Admin CRUD on reference-data lookups (SPEC §3.11/§9.3 "paramétrage des
 * référentiels/catégories" + "gestion des types documentaires") — document categories and
 * certification types. Backend enforces ADMIN:READ/CREATE/UPDATE server-side; this guard is
 * cosmetic only.
 */
@Injectable({ providedIn: 'root' })
export class ReferenceDataService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/admin`;

  // --- document categories --------------------------------------------------------------------

  listDocumentCategories(): Observable<CategoryEntry[]> {
    return this.http.get<CategoryEntry[]>(`${this.base}/document-categories`);
  }

  createDocumentCategory(payload: CreateCategoryPayload): Observable<CategoryEntry> {
    return this.http.post<CategoryEntry>(`${this.base}/document-categories`, payload);
  }

  updateDocumentCategory(id: string, payload: UpdateCategoryPayload): Observable<CategoryEntry> {
    return this.http.put<CategoryEntry>(`${this.base}/document-categories/${id}`, payload);
  }

  deactivateDocumentCategory(id: string): Observable<CategoryEntry> {
    return this.http.put<CategoryEntry>(`${this.base}/document-categories/${id}/deactivate`, {});
  }

  reactivateDocumentCategory(id: string): Observable<CategoryEntry> {
    return this.http.put<CategoryEntry>(`${this.base}/document-categories/${id}/reactivate`, {});
  }

  // --- certification types ----------------------------------------------------------------------

  listCertificationTypes(): Observable<CertificationTypeEntry[]> {
    return this.http.get<CertificationTypeEntry[]>(`${this.base}/certification-types`);
  }

  createCertificationType(
    payload: CreateCertificationTypePayload,
  ): Observable<CertificationTypeEntry> {
    return this.http.post<CertificationTypeEntry>(`${this.base}/certification-types`, payload);
  }

  updateCertificationType(
    id: string,
    payload: UpdateCertificationTypePayload,
  ): Observable<CertificationTypeEntry> {
    return this.http.put<CertificationTypeEntry>(`${this.base}/certification-types/${id}`, payload);
  }

  deactivateCertificationType(id: string): Observable<CertificationTypeEntry> {
    return this.http.put<CertificationTypeEntry>(
      `${this.base}/certification-types/${id}/deactivate`,
      {},
    );
  }

  reactivateCertificationType(id: string): Observable<CertificationTypeEntry> {
    return this.http.put<CertificationTypeEntry>(
      `${this.base}/certification-types/${id}/reactivate`,
      {},
    );
  }
}
