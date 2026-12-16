import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { postNdjson } from '../../core/services/ndjson-stream';
import { environment } from '../../../environments/environment';
import { AiGenerationEvent } from '../ai-assistant/ai.models';
import {
  AccessLogEntry,
  DelegationRequest,
  DelegationResponse,
  DistributeRequest,
  DistributionResponse,
  DocumentCategory,
  DocumentDetail,
  DocumentMetadata,
  DocumentRow,
  DocumentSearchFilters,
  DocumentKeyInfo,
  DocumentSummary,
  DocumentVersion,
  InboxItem,
  ReceiptStatus,
  ValidationStateResponse,
  ValidationStep,
} from './documents.models';

@Injectable({ providedIn: 'root' })
export class DocumentsService {
  private readonly http = inject(HttpClient);
  private readonly api = `${environment.apiUrl}/api/v1`;

  /** SPEC §8.6 "recherche avancée" — full-text (title/description/content) + date-range filters. */
  search(filters: DocumentSearchFilters): Observable<DocumentRow[]> {
    let params = new HttpParams();
    if (filters.query) params = params.set('query', filters.query);
    if (filters.category) params = params.set('category', filters.category);
    if (filters.aisType) params = params.set('aisType', filters.aisType);
    if (filters.validationState) params = params.set('validationState', filters.validationState);
    if (filters.includeArchived) params = params.set('includeArchived', 'true');
    if (filters.createdFrom) params = params.set('createdFrom', filters.createdFrom);
    if (filters.createdTo) params = params.set('createdTo', filters.createdTo);
    if (filters.publishedFrom) params = params.set('publishedFrom', filters.publishedFrom);
    if (filters.publishedTo) params = params.set('publishedTo', filters.publishedTo);
    return this.http.get<DocumentRow[]>(`${this.api}/documents`, { params });
  }

  get(id: string): Observable<DocumentDetail> {
    return this.http.get<DocumentDetail>(`${this.api}/documents/${id}`);
  }

  upload(meta: DocumentMetadata, file: File): Observable<DocumentDetail> {
    const form = new FormData();
    this.appendMeta(form, meta);
    form.append('file', file);
    return this.http.post<DocumentDetail>(`${this.api}/documents`, form);
  }

  addVersion(id: string, file: File, note: string | null): Observable<DocumentVersion> {
    const form = new FormData();
    if (note) form.append('note', note);
    form.append('file', file);
    return this.http.post<DocumentVersion>(`${this.api}/documents/${id}/versions`, form);
  }

  updateMetadata(id: string, meta: DocumentMetadata): Observable<DocumentDetail> {
    return this.http.put<DocumentDetail>(`${this.api}/documents/${id}`, meta);
  }

  delete(id: string): Observable<void> {
    return this.http.delete<void>(`${this.api}/documents/${id}`);
  }

  listCategories(): Observable<DocumentCategory[]> {
    return this.http.get<DocumentCategory[]>(`${this.api}/document-categories`);
  }

  /** SPEC §8.8 — AI-generated summary of this document's latest version, grounded and cited. */
  summarize(id: string): Observable<DocumentSummary> {
    return this.http.post<DocumentSummary>(`${this.api}/ai/documents/${id}/summary`, {});
  }

  /** Same summary, streamed word by word (NDJSON: meta, token…, done or error). */
  summarizeStream(id: string): Observable<AiGenerationEvent> {
    return postNdjson<AiGenerationEvent>(this.http, `${this.api}/ai/documents/${id}/summary/stream`, {});
  }

  /** SPEC §16.1 — key information (references, runways, times, thresholds…) of the latest version. */
  keyInfo(id: string): Observable<DocumentKeyInfo> {
    return this.http.post<DocumentKeyInfo>(`${this.api}/ai/documents/${id}/key-info`, {});
  }

  // --- AIS distribution & read receipts -------------------------------------

  distribute(id: string, request: DistributeRequest): Observable<DistributionResponse[]> {
    return this.http.post<DistributionResponse[]>(
      `${this.api}/documents/${id}/distributions`,
      request,
    );
  }

  distributions(id: string): Observable<DistributionResponse[]> {
    return this.http.get<DistributionResponse[]>(`${this.api}/documents/${id}/distributions`);
  }

  receiptStatus(id: string): Observable<ReceiptStatus> {
    return this.http.get<ReceiptStatus>(`${this.api}/documents/${id}/receipts`);
  }

  accessLog(id: string): Observable<AccessLogEntry[]> {
    return this.http.get<AccessLogEntry[]>(`${this.api}/documents/${id}/access-log`);
  }

  inbox(): Observable<InboxItem[]> {
    return this.http.get<InboxItem[]>(`${this.api}/ais/inbox`);
  }

  markRead(id: string): Observable<InboxItem> {
    return this.http.post<InboxItem>(`${this.api}/ais/inbox/${id}/read`, {});
  }

  // --- validation workflow --------------------------------------------------

  /** Apply a workflow transition. {@code action} maps to the matching backend endpoint. */
  transition(
    id: string,
    action:
      | 'submit'
      | 'start-review'
      | 'approve'
      | 'reject'
      | 'publish'
      | 'return-to-draft'
      | 'archive',
    comment: string | null,
  ): Observable<ValidationStateResponse> {
    return this.http.post<ValidationStateResponse>(`${this.api}/documents/${id}/${action}`, {
      comment,
    });
  }

  validationHistory(id: string): Observable<ValidationStep[]> {
    return this.http.get<ValidationStep[]>(`${this.api}/documents/${id}/validation-history`);
  }

  createDelegation(id: string, request: DelegationRequest): Observable<DelegationResponse> {
    return this.http.post<DelegationResponse>(`${this.api}/documents/${id}/delegations`, request);
  }

  delegations(id: string): Observable<DelegationResponse[]> {
    return this.http.get<DelegationResponse[]>(`${this.api}/documents/${id}/delegations`);
  }

  revokeDelegation(delegationId: string): Observable<DelegationResponse> {
    return this.http.delete<DelegationResponse>(`${this.api}/delegations/${delegationId}`);
  }

  /**
   * Fetch a version's bytes and trigger a browser download. Returns an Observable so callers can
   * surface a failure (e.g. a seeded demo document with no backing file, or a permission issue) —
   * it used to subscribe internally and swallow errors, which looked like "nothing happens".
   */
  download(id: string, version: number | null, fileName: string): Observable<void> {
    let params = new HttpParams();
    if (version != null) params = params.set('version', version);
    return this.http
      .get(`${this.api}/documents/${id}/download`, { params, responseType: 'blob' })
      .pipe(
        map((blob) => {
          const url = URL.createObjectURL(blob);
          const a = document.createElement('a');
          a.href = url;
          a.download = fileName;
          document.body.appendChild(a);
          a.click();
          a.remove();
          URL.revokeObjectURL(url);
        }),
      );
  }

  private appendMeta(form: FormData, meta: DocumentMetadata): void {
    form.append('title', meta.title);
    form.append('categoryCode', meta.categoryCode);
    if (meta.description) form.append('description', meta.description);
    meta.tags.forEach((t) => form.append('tags', t));
    if (meta.aisType) form.append('aisType', meta.aisType);
    if (meta.reference) form.append('reference', meta.reference);
    if (meta.effectiveDate) form.append('effectiveDate', meta.effectiveDate);
    if (meta.expiryDate) form.append('expiryDate', meta.expiryDate);
    if (meta.revision) form.append('revision', meta.revision);
  }
}
