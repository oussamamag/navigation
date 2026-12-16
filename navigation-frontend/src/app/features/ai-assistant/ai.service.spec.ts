import { HttpDownloadProgressEvent, HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AiStreamEvent } from './ai.models';
import { AiService } from './ai.service';

const progress = (loaded: number, partialText: string): HttpDownloadProgressEvent => ({
  type: HttpEventType.DownloadProgress,
  loaded,
  partialText,
});

describe('AiService.askStream (réponse progressive)', () => {
  let service: AiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('émet chaque ligne complète une seule fois, au fil de la réception', () => {
    const events: AiStreamEvent[] = [];
    let completed = false;
    service.askStream('Quand lève-t-on les LVP ?', false).subscribe({
      next: (e) => events.push(e),
      complete: () => (completed = true),
    });

    const req = http.expectOne((r) => r.url.endsWith('/api/v1/ai/ask/stream'));
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ question: 'Quand lève-t-on les LVP ?', synthesis: false, threadId: null });

    const meta = '{"type":"meta","sources":[],"provider":"ollama","model":"qwen2.5:0.5b"}\n';
    const t1 = '{"type":"token","text":"Les LVP "}\n';
    const t2 = '{"type":"token","text":"sont levées."}\n';
    const done = '{"type":"done","conversationId":"c1"}\n';

    // 1er paquet : meta complète + début de ligne coupée (ne doit pas être émise).
    req.event(progress(1, meta + t1.slice(0, 10)));
    expect(events.map((e) => e.type)).toEqual(['meta']);

    // 2e paquet : la ligne coupée est complétée.
    req.event(progress(2, meta + t1 + t2));
    expect(events.map((e) => e.type)).toEqual(['meta', 'token', 'token']);

    req.flush(meta + t1 + t2 + done);
    expect(events.map((e) => e.type)).toEqual(['meta', 'token', 'token', 'done']);
    expect(events.filter((e) => e.type === 'token').map((e) => (e as { text: string }).text).join(''))
      .toBe('Les LVP sont levées.');
    expect(completed).toBeTrue();
  });
});
