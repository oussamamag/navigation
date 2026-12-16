import {
  HttpClient,
  HttpDownloadProgressEvent,
  HttpEvent,
  HttpEventType,
  HttpParams,
} from '@angular/common/http';
import { Observable } from 'rxjs';

/**
 * POSTs to an endpoint that streams NDJSON (one JSON object per line) and emits each object as
 * soon as its line is complete. Uses HttpClient download-progress events (partialText), so the
 * interceptors — Bearer token, offline queue — still apply exactly as for any other call.
 * Used by every progressive ("word by word") AI answer.
 */
export function postNdjson<T>(
  http: HttpClient,
  url: string,
  body: unknown,
  params?: HttpParams,
): Observable<T> {
  return new Observable<T>((subscriber) => {
    let consumed = 0;
    const emitLines = (text: string, final: boolean) => {
      const end = final ? text.length : text.lastIndexOf('\n') + 1;
      if (end <= consumed) {
        return;
      }
      for (const line of text.slice(consumed, end).split('\n')) {
        if (line.trim()) {
          try {
            subscriber.next(JSON.parse(line) as T);
          } catch {
            // ligne incomplète ou illisible : ignorée
          }
        }
      }
      consumed = end;
    };
    const sub = http
      .post(url, body, { observe: 'events', reportProgress: true, responseType: 'text', params })
      .subscribe({
        next: (event: HttpEvent<string>) => {
          if (event.type === HttpEventType.DownloadProgress) {
            emitLines((event as HttpDownloadProgressEvent).partialText ?? '', false);
          } else if (event.type === HttpEventType.Response) {
            emitLines(event.body ?? '', true);
            subscriber.complete();
          }
        },
        error: (err) => subscriber.error(err),
      });
    return () => sub.unsubscribe();
  });
}
