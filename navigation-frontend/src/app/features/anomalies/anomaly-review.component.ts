import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { Anomaly, AnomalyReviewStatus, AnomalyType } from './anomalies.models';
import { AnomaliesService } from './anomalies.service';

const TYPE_ICON: Record<AnomalyType, string> = {
  OUTLIER_DELAY: 'schedule',
  ARRIVAL_BEFORE_DEPARTURE: 'swap_horiz',
  ACTUAL_TIME_STATUS_MISMATCH: 'sync_problem',
  MISSING_COMPLETION_DATA: 'rule',
  VOLUME_SPIKE: 'trending_up',
};

const TYPE_LABEL: Record<AnomalyType, string> = {
  OUTLIER_DELAY: 'Retard atypique',
  ARRIVAL_BEFORE_DEPARTURE: 'Incohérence temporelle',
  ACTUAL_TIME_STATUS_MISMATCH: 'Statut non mis à jour',
  MISSING_COMPLETION_DATA: 'Données incomplètes',
  VOLUME_SPIKE: 'Volume inhabituel',
};

/**
 * Anomaly review screen (SPEC §3.10 Phase 3, governed by §6.2). Lists NON-CRITICAL detection
 * candidates with their explanation (why they fired), and lets a validation-capable user confirm or
 * dismiss each one — a dismissal requires a justification comment. The prominent banner frames every
 * item as an advisory flag needing human judgement; nothing here is an automatic operational action.
 */
@Component({
  selector: 'app-anomaly-review',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSnackBarModule,
  ],
  templateUrl: './anomaly-review.component.html',
  styleUrl: './anomaly-review.component.scss',
})
export class AnomalyReviewComponent implements OnInit {
  private readonly api = inject(AnomaliesService);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly anomalies = signal<Anomaly[]>([]);
  readonly loading = signal(true);
  readonly canReview = this.auth.hasPermission('ANOMALIES:REVIEW');

  /** Id of the candidate whose review panel is expanded, and its comment draft. */
  readonly openId = signal<string | null>(null);
  comment = '';

  status: AnomalyReviewStatus | '' = 'NEW';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.openId.set(null);
    this.api.list(this.status).subscribe({
      next: (p) => {
        this.anomalies.set(p.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  refresh(): void {
    this.api.refresh().subscribe({
      next: (r) => {
        this.snack.open(
          r.created > 0 ? `${r.created} nouveau(x) signalement(s)` : 'Aucun nouveau signalement',
          'OK',
          { duration: 2500 },
        );
        this.load();
      },
      error: () => this.snack.open('Analyse impossible', 'Fermer', { duration: 4000 }),
    });
  }

  toggleReview(a: Anomaly): void {
    this.comment = '';
    this.openId.set(this.openId() === a.id ? null : a.id);
  }

  confirm(a: Anomaly): void {
    this.api.confirm(a.id, this.comment).subscribe({
      next: () => {
        this.snack.open('Signalement confirmé', 'OK', { duration: 2000 });
        this.load();
      },
      error: (e) =>
        this.snack.open(e?.error?.detail ?? 'Impossible', 'Fermer', { duration: 4000 }),
    });
  }

  dismiss(a: Anomaly): void {
    if (!this.comment.trim()) {
      this.snack.open('Un motif est requis pour rejeter un signalement', 'OK', { duration: 3000 });
      return;
    }
    this.api.dismiss(a.id, this.comment.trim()).subscribe({
      next: () => {
        this.snack.open('Signalement rejeté', 'OK', { duration: 2000 });
        this.load();
      },
      error: (e) =>
        this.snack.open(e?.error?.detail ?? 'Impossible', 'Fermer', { duration: 4000 }),
    });
  }

  icon(type: AnomalyType): string {
    return TYPE_ICON[type];
  }

  typeLabel(type: AnomalyType): string {
    return TYPE_LABEL[type];
  }

  sevClass(a: Anomaly): string {
    return a.severity.toLowerCase();
  }
}
