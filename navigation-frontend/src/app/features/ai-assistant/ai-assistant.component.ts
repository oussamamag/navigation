import {
  AfterViewChecked,
  Component,
  ElementRef,
  OnDestroy,
  OnInit,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { DatePipe } from '@angular/common';
import { AiInfo, QAEntry, ThreadSummary } from './ai.models';
import { AiService } from './ai.service';

/** Où l'onglet garde le fil en cours, pour le retrouver après un rechargement de la page. Le
 * serveur ne rouvre un fil que pour son auteur : un identifiant seul ne donne accès à rien. */
const THREAD_KEY = 'navigation.ai.threadId';

function readThread(): string | null {
  try {
    return sessionStorage.getItem(THREAD_KEY);
  } catch {
    return null;
  }
}

function writeThread(id: string | null): void {
  try {
    if (id) {
      sessionStorage.setItem(THREAD_KEY, id);
    } else {
      sessionStorage.removeItem(THREAD_KEY);
    }
  } catch {
    // stockage indisponible (navigation privée) : la mémoire reste valable pour la page en cours
  }
}

/** Rotating status text while the assistant is working, so a long wait doesn't feel stuck. */
const THINKING_STEPS = [
  'Recherche dans les documents…',
  'Analyse des extraits pertinents…',
  'Rédaction de la réponse…',
];

/** SPEC §8.8 "synthèse d'informations" — broader mode: more excerpts, across documents. */
const SYNTHESIS_THINKING_STEPS = [
  'Recherche élargie dans les documents…',
  'Repérage des points communs et divergences…',
  'Rédaction de la synthèse…',
];

@Component({
  selector: 'app-ai-assistant',
  standalone: true,
  imports: [
    FormsModule,
    RouterLink,
    PageHeaderComponent,
    MatButtonModule,
    MatIconModule,
    MatMenuModule,
    MatTooltipModule,
    DatePipe,
  ],
  templateUrl: './ai-assistant.component.html',
  styleUrl: './ai-assistant.component.scss',
})
export class AiAssistantComponent implements OnInit, AfterViewChecked, OnDestroy {
  private readonly api = inject(AiService);

  readonly info = signal<AiInfo | null>(null);
  readonly history = signal<QAEntry[]>([]);
  readonly thinkingLabel = signal(THINKING_STEPS[0]);
  /** SPEC §8.8 "synthèse d'informations" — when on, the composer asks for a broader synthesis
   * across documents instead of a single-question answer (RagService#synthesize). */
  readonly synthesisMode = signal(false);
  /** Conversation thread (assistant memory): set by the server on the first answer, sent back
   * with each follow-up question, reset by "Nouvelle conversation". */
  private threadId: string | null = null;
  /** « Mes conversations » : mes fils précédents, chargés à l'ouverture du menu. */
  readonly threads = signal<ThreadSummary[]>([]);
  draft = '';
  private scroll = false;
  private thinkingTimer?: ReturnType<typeof setInterval>;

  @ViewChild('feed') feed?: ElementRef<HTMLDivElement>;
  @ViewChild('composerInput') composerInput?: ElementRef<HTMLInputElement>;

  ngOnInit(): void {
    this.api.info().subscribe({ next: (i) => this.info.set(i) });
    const saved = readThread();
    if (saved) {
      this.open(saved); // retrouve la conversation en cours après un rechargement
    }
  }

  loadThreads(): void {
    this.api.threads().subscribe({ next: (t) => this.threads.set(t), error: () => this.threads.set([]) });
  }

  /** Reopens one of my conversations: its exchanges come back, and follow-ups continue it. */
  open(threadId: string): void {
    if (this.busy) {
      return;
    }
    this.api.thread(threadId).subscribe({
      next: (exchanges) => {
        this.threadId = threadId;
        writeThread(threadId);
        this.history.set(exchanges.map((x) => ({
          question: x.question.replace(/^Synthèse : /, ''),
          answer: x.answer,
          sources: x.sources,
          loading: false,
          synthesis: x.synthesis,
        })));
        this.scroll = true;
      },
      error: () => {
        // fil introuvable (supprimé, ou pas le mien) : on repart d'une conversation neuve
        this.threadId = null;
        writeThread(null);
      },
    });
  }

  ngAfterViewChecked(): void {
    if (this.scroll && this.feed) {
      this.feed.nativeElement.scrollTop = this.feed.nativeElement.scrollHeight;
      this.scroll = false;
    }
  }

  ngOnDestroy(): void {
    this.stopThinking();
  }

  get busy(): boolean {
    return this.history().some((h) => h.loading || h.streaming);
  }

  ask(): void {
    const question = this.draft.trim();
    if (!question || this.busy) {
      return;
    }
    this.draft = '';
    this.send({ question, answer: '', sources: [], loading: true, synthesis: this.synthesisMode() });
  }

  retry(entry: QAEntry): void {
    if (this.busy) {
      return;
    }
    this.call(this.patch(entry, {
      loading: true,
      streaming: false,
      error: false,
      errorMessage: undefined,
      answer: '',
      sources: [],
    }));
  }

  clear(): void {
    if (this.busy) {
      return;
    }
    this.history.set([]);
    this.threadId = null; // nouvelle conversation : l'assistant oublie les échanges précédents
    writeThread(null);
  }

  private send(entry: QAEntry): void {
    this.history.update((h) => [...h, entry]);
    this.scroll = true;
    this.call(entry);
  }

  /**
   * Progressive answer: the thinking indicator stays until the first words arrive, then the text
   * grows as the model writes it; the sources are shown once the answer is complete. Same
   * governance as before (server side): sources, refusal, journal.
   */
  private call(entry: QAEntry): void {
    this.startThinking(entry.synthesis ?? false);
    let current = entry;
    let pendingSources = entry.sources;
    let failed = false;
    this.api.askStream(entry.question, entry.synthesis ?? false, this.threadId).subscribe({
      next: (event) => {
        switch (event.type) {
          case 'meta':
            pendingSources = event.sources;
            this.threadId = event.threadId ?? this.threadId;
            writeThread(this.threadId);
            break;
          case 'token':
            if (current.loading) {
              this.stopThinking();
            }
            current = this.patch(current, {
              loading: false,
              streaming: true,
              answer: current.answer + event.text,
            });
            break;
          case 'error':
            failed = true;
            this.stopThinking();
            current = this.patch(current, {
              loading: false,
              streaming: false,
              error: !current.answer,
              errorMessage: event.message,
              answer: current.answer
                ? `${current.answer}\n\n[Réponse interrompue : ${event.message}]`
                : '',
            });
            break;
          case 'done':
            current = this.patch(current, {
              loading: false,
              streaming: false,
              sources: pendingSources,
              unverified: event.unverified ?? [],
            });
            break;
        }
      },
      error: (err: HttpErrorResponse) => {
        this.stopThinking();
        current = this.patch(current, {
          loading: false,
          streaming: false,
          error: !current.answer,
          errorMessage: this.describeError(err),
        });
        this.focusComposer();
      },
      complete: () => {
        this.stopThinking();
        if (current.loading || current.streaming) {
          // Flux terminé sans « done » : on fige ce qui a été reçu.
          current = this.patch(current, {
            loading: false,
            streaming: false,
            sources: failed ? [] : pendingSources,
            error: !current.answer,
            errorMessage: current.answer ? undefined : 'Le service IA est momentanément indisponible.',
          });
        }
        this.focusComposer();
      },
    });
  }

  private describeError(err: HttpErrorResponse): string {
    if (err.status === 0) {
      return "Impossible de contacter le serveur — vérifiez votre connexion.";
    }
    if (err.status === 403) {
      return "Vous n'avez pas la permission de consulter la documentation.";
    }
    if (err.status === 401) {
      return 'Votre session a expiré. Reconnectez-vous.';
    }
    return err.error?.detail || 'Le service IA est momentanément indisponible.';
  }

  private startThinking(synthesis: boolean): void {
    const steps = synthesis ? SYNTHESIS_THINKING_STEPS : THINKING_STEPS;
    let i = 0;
    this.thinkingLabel.set(steps[0]);
    this.thinkingTimer = setInterval(() => {
      i = (i + 1) % steps.length;
      this.thinkingLabel.set(steps[i]);
    }, 1800);
  }

  private stopThinking(): void {
    if (this.thinkingTimer) {
      clearInterval(this.thinkingTimer);
      this.thinkingTimer = undefined;
    }
  }

  private focusComposer(): void {
    queueMicrotask(() => this.composerInput?.nativeElement.focus());
  }

  /** Replaces the entry immutably and returns the new object, to patch it again later. */
  private patch(target: QAEntry, changes: Partial<QAEntry>): QAEntry {
    const updated = { ...target, ...changes };
    this.history.update((h) => h.map((e) => (e === target ? updated : e)));
    this.scroll = true;
    return updated;
  }
}
