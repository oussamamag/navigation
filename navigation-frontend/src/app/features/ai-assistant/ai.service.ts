import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { postNdjson } from '../../core/services/ndjson-stream';
import { environment } from '../../../environments/environment';
import {
  AiGenerationEvent,
  AiInfo,
  AiStreamEvent,
  AskResponse,
  ThreadExchange,
  ThreadSummary,
  ClassificationSuggestion,
  ReportDraftResponse,
  StatsInsightResponse,
} from './ai.models';

@Injectable({ providedIn: 'root' })
export class AiService {
  private readonly http = inject(HttpClient);
  private readonly base = `${environment.apiUrl}/api/v1/ai`;

  info(): Observable<AiInfo> {
    return this.http.get<AiInfo>(`${this.base}/info`);
  }

  ask(question: string): Observable<AskResponse> {
    return this.http.post<AskResponse>(`${this.base}/ask`, { question });
  }

  /**
   * Same governed answer as ask()/synthesize(), streamed word by word (NDJSON: meta with the
   * sources and the conversation thread, token pieces, done, or error). threadId continues an
   * existing conversation (assistant memory); null starts a new one.
   */
  askStream(question: string, synthesis: boolean, threadId: string | null = null): Observable<AiStreamEvent> {
    return postNdjson<AiStreamEvent>(this.http, `${this.base}/ask/stream`, { question, synthesis, threadId });
  }

  /** My assistant conversations, newest first (only my own). */
  threads(): Observable<ThreadSummary[]> {
    return this.http.get<ThreadSummary[]>(`${this.base}/threads`);
  }

  /** Reopen one of my conversations. */
  thread(threadId: string): Observable<ThreadExchange[]> {
    return this.http.get<ThreadExchange[]>(`${this.base}/threads/${threadId}`);
  }

  /** Apron report draft, streamed word by word (meta: date, movements, entryCount, model). */
  draftApronReportStream(date: string): Observable<AiGenerationEvent> {
    let params = new HttpParams();
    if (date) params = params.set('date', date);
    return postNdjson<AiGenerationEvent>(this.http, `${this.base}/apron/report-draft/stream`, {}, params);
  }

  /** Statistics narrative, streamed word by word. */
  statisticsInsightStream(from: string | null, to: string | null): Observable<AiGenerationEvent> {
    let params = new HttpParams();
    if (from) params = params.set('from', `${from}T00:00:00Z`);
    if (to) params = params.set('to', `${to}T23:59:59Z`);
    return postNdjson<AiGenerationEvent>(this.http, `${this.base}/statistics/insight/stream`, {}, params);
  }

  /** SPEC §8.8 "synthèse d'informations" — broader than ask(): more excerpts, across documents. */
  synthesize(topic: string): Observable<AskResponse> {
    return this.http.post<AskResponse>(`${this.base}/documents/synthesize`, { topic });
  }

  /** SPEC §8.8 "classification automatique" — suggestion for a not-yet-created document. */
  classifyUpload(title: string, file: File): Observable<ClassificationSuggestion> {
    const form = new FormData();
    if (title) form.append('title', title);
    form.append('file', file);
    return this.http.post<ClassificationSuggestion>(`${this.base}/documents/classify`, form);
  }

  /** SPEC §8.8 "classification automatique" — (re-)suggestion for an existing document. */
  classifyDocument(documentId: string): Observable<ClassificationSuggestion> {
    return this.http.post<ClassificationSuggestion>(
      `${this.base}/documents/${documentId}/classify`,
      {},
    );
  }

  /** SPEC §8.8 "aide à la rédaction de rapports" — narrative draft for the apron daily report. */
  draftApronReport(date: string): Observable<ReportDraftResponse> {
    let params = new HttpParams();
    if (date) params = params.set('date', date);
    return this.http.post<ReportDraftResponse>(`${this.base}/apron/report-draft`, {}, { params });
  }

  /** SPEC §8.8 "aide à l'analyse statistique" — narrative read of the traffic statistics. */
  statisticsInsight(from: string | null, to: string | null): Observable<StatsInsightResponse> {
    let params = new HttpParams();
    if (from) params = params.set('from', `${from}T00:00:00Z`);
    if (to) params = params.set('to', `${to}T23:59:59Z`);
    return this.http.post<StatsInsightResponse>(`${this.base}/statistics/insight`, {}, { params });
  }
}
