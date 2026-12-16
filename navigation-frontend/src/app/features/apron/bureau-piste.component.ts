import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { AiService } from '../ai-assistant/ai.service';
import { ReportDraftResponse } from '../ai-assistant/ai.models';
import { FlightStatusBadgeComponent } from '../flights/flight-status-badge.component';
import { Flight } from '../flights/flights.models';
import { FlightsService } from '../flights/flights.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import {
  APRON_CATEGORIES,
  COORDINATION_TARGETS,
  ApronCategory,
  ApronLogEntry,
  ApronSeverity,
  CoordinationTarget,
} from './apron.models';
import { ApronService } from './apron.service';

@Component({
  selector: 'app-bureau-piste',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    FlightStatusBadgeComponent,
    MatCardModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatSnackBarModule,
  ],
  templateUrl: './bureau-piste.component.html',
  styleUrl: './bureau-piste.component.scss',
})
export class BureauPisteComponent implements OnInit {
  private readonly apron = inject(ApronService);
  private readonly flightsApi = inject(FlightsService);
  private readonly ai = inject(AiService);
  private readonly snack = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);

  readonly movements = signal<Flight[]>([]);
  readonly entries = signal<ApronLogEntry[]>([]);
  readonly loading = signal(true);
  readonly categories = APRON_CATEGORIES;
  readonly coordinationTargets = COORDINATION_TARGETS;

  /** SPEC §8.8 "aide à la rédaction de rapports" — AI-drafted narrative, reviewed by the human
   * before it is used in/alongside the real CSV/PDF/Excel report. */
  readonly draftingReport = signal(false);
  readonly reportDraft = signal<ReportDraftResponse | null>(null);

  readonly canCreate = this.auth.hasPermission('APRON:CREATE');
  readonly canDelete = this.auth.hasPermission('APRON:DELETE');
  readonly canRoute = this.auth.hasPermission('APRON:UPDATE');
  readonly canSeeMovements = this.auth.hasPermission('FLIGHTS:READ');

  date = new Date().toISOString().slice(0, 10);
  filterCategory: ApronCategory | '' = '';

  // composer
  category: ApronCategory = 'COORDINATION';
  severity: ApronSeverity = 'INFO';
  message = '';
  flightNumber = '';

  // routing popover state: the entry currently being routed, if any
  readonly routingEntryId = signal<string | null>(null);
  routeTarget: CoordinationTarget = 'AIS';
  routeNote = '';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.apron.list(this.date, this.filterCategory).subscribe({
      next: (p) => {
        this.entries.set(p.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
    if (this.canSeeMovements) {
      this.flightsApi.forDay(this.date).subscribe({ next: (p) => this.movements.set(p.content) });
    }
  }

  add(): void {
    const msg = this.message.trim();
    if (!msg) return;
    this.apron
      .create({
        category: this.category,
        severity: this.category === 'INCIDENT' ? this.severity : 'INFO',
        message: msg,
        flightNumber: this.flightNumber.trim() || null,
      })
      .subscribe({
        next: () => {
          this.message = '';
          this.flightNumber = '';
          this.snack.open('Entrée enregistrée', 'OK', { duration: 1800 });
          this.load();
        },
        error: (e) => this.snack.open(e?.error?.detail ?? 'Enregistrement impossible', 'Fermer', { duration: 5000 }),
      });
  }

  remove(entry: ApronLogEntry): void {
    this.apron.delete(entry.id).subscribe({
      next: () => {
        this.snack.open('Entrée supprimée', 'OK', { duration: 1500 });
        this.load();
      },
      error: (e) => this.snack.open(e?.error?.detail ?? 'Suppression impossible', 'Fermer', { duration: 5000 }),
    });
  }

  report(): void {
    this.apron.report(this.date);
  }

  reportPdf(): void {
    this.apron.reportPdf(this.date);
  }

  reportExcel(): void {
    this.apron.reportExcel(this.date);
  }

  draftReport(): void {
    this.draftingReport.set(true);
    this.reportDraft.set(null);
    // Réponse progressive : la carte apparaît au premier mot et le texte grandit au fil de l'écriture.
    let pending: ReportDraftResponse | null = null;
    this.ai.draftApronReportStream(this.date).subscribe({
      next: (e) => {
        switch (e.type) {
          case 'meta':
            pending = {
              conversationId: '',
              date: String(e['date'] ?? this.date),
              movements: Number(e['movements'] ?? 0),
              entryCount: Number(e['entryCount'] ?? 0),
              draft: '',
              provider: e.provider,
              model: e.model,
            };
            break;
          case 'token':
            if (this.draftingReport()) {
              this.draftingReport.set(false);
              this.reportDraft.set(pending);
            }
            this.reportDraft.update((d) => (d ? { ...d, draft: d.draft + e.text } : d));
            break;
          case 'done':
            this.draftingReport.set(false);
            this.reportDraft.update((d) =>
              d ? { ...d, conversationId: e.conversationId, unverified: e.unverified ?? [] } : d,
            );
            break;
          case 'error':
            this.draftingReport.set(false);
            this.snack.open(e.message, 'Fermer', { duration: 5000 });
            break;
        }
      },
      error: (e) => {
        this.draftingReport.set(false);
        this.snack.open(e?.error?.detail ?? 'Brouillon impossible', 'Fermer', { duration: 5000 });
      },
      complete: () => this.draftingReport.set(false),
    });
  }

  closeReportDraft(): void {
    this.reportDraft.set(null);
  }

  openFlight(f: Flight): void {
    this.router.navigate(['/flights', f.id]);
  }

  categoryClass(c: ApronCategory): string {
    return {
      MOVEMENT: 'cat-move',
      COORDINATION: 'cat-coord',
      OBSERVATION: 'cat-obs',
      INCIDENT: 'cat-inc',
      OTHER: 'cat-other',
    }[c];
  }

  // --- inter-service coordination routing (SPEC §8.2) ------------------------

  /** Can this entry be routed right now? Not while a routing is already in flight. */
  canRouteEntry(entry: ApronLogEntry): boolean {
    return this.canRoute
      && entry.coordinationStatus !== 'ROUTED'
      && entry.coordinationStatus !== 'ACKNOWLEDGED';
  }

  openRouting(entry: ApronLogEntry): void {
    this.routingEntryId.set(entry.id);
    this.routeTarget = 'AIS';
    this.routeNote = '';
  }

  cancelRouting(): void {
    this.routingEntryId.set(null);
  }

  submitRouting(entry: ApronLogEntry): void {
    this.apron.route(entry.id, { target: this.routeTarget, note: this.routeNote.trim() || null }).subscribe({
      next: () => {
        this.routingEntryId.set(null);
        this.snack.open(`Routé vers ${this.routeTarget}`, 'OK', { duration: 2000 });
        this.load();
      },
      error: (e) => this.snack.open(e?.error?.detail ?? 'Routage impossible', 'Fermer', { duration: 5000 }),
    });
  }

  coordinationStatusLabel(entry: ApronLogEntry): string {
    switch (entry.coordinationStatus) {
      case 'ROUTED':
        return `→ ${entry.coordinationTarget} · en attente`;
      case 'ACKNOWLEDGED':
        return `→ ${entry.coordinationTarget} · pris en charge`;
      case 'RESOLVED':
        return `→ ${entry.coordinationTarget} · résolu`;
      case 'REJECTED':
        return `→ ${entry.coordinationTarget} · rejeté${entry.coordinationResolutionNote ? ' : ' + entry.coordinationResolutionNote : ''}`;
      default:
        return '';
    }
  }

  coordinationStatusClass(entry: ApronLogEntry): string {
    switch (entry.coordinationStatus) {
      case 'ROUTED':
        return 'coord-routed';
      case 'ACKNOWLEDGED':
        return 'coord-ack';
      case 'RESOLVED':
        return 'coord-resolved';
      case 'REJECTED':
        return 'coord-rejected';
      default:
        return '';
    }
  }
}
