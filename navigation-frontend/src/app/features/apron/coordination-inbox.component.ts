import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { ApronLogEntry, CoordinationStatus } from './apron.models';
import { ApronService } from './apron.service';

/**
 * "My coordination inbox": apron log entries routed to a service the current user holds a role
 * for (SPEC §8.2 "coordination interservices") — acknowledge, resolve, or reject with a reason.
 * The backend restricts every action to the role actually routed to (not just any coordination
 * role), so this screen only ever shows what server-side filtering already scoped to the caller.
 */
@Component({
  selector: 'app-coordination-inbox',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatProgressBarModule,
    MatSnackBarModule,
  ],
  templateUrl: './coordination-inbox.component.html',
  styleUrl: './coordination-inbox.component.scss',
})
export class CoordinationInboxComponent implements OnInit {
  private readonly apron = inject(ApronService);
  private readonly snack = inject(MatSnackBar);

  readonly entries = signal<ApronLogEntry[]>([]);
  readonly loading = signal(true);

  /** The entry currently being rejected, while the reason prompt is open. */
  readonly rejectingId = signal<string | null>(null);
  rejectReason = '';

  status: CoordinationStatus | '' = 'ROUTED';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.apron.inbox(this.status).subscribe({
      next: (p) => {
        this.entries.set(p.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  acknowledge(entry: ApronLogEntry): void {
    this.apron.acknowledge(entry.id).subscribe({
      next: () => {
        this.snack.open('Pris en charge', 'OK', { duration: 1800 });
        this.load();
      },
      error: (e) => this.snack.open(e?.error?.detail ?? 'Action impossible', 'Fermer', { duration: 5000 }),
    });
  }

  resolve(entry: ApronLogEntry): void {
    this.apron.resolve(entry.id).subscribe({
      next: () => {
        this.snack.open('Marqué résolu', 'OK', { duration: 1800 });
        this.load();
      },
      error: (e) => this.snack.open(e?.error?.detail ?? 'Action impossible', 'Fermer', { duration: 5000 }),
    });
  }

  openReject(entry: ApronLogEntry): void {
    this.rejectingId.set(entry.id);
    this.rejectReason = '';
  }

  cancelReject(): void {
    this.rejectingId.set(null);
  }

  submitReject(entry: ApronLogEntry): void {
    const reason = this.rejectReason.trim();
    if (!reason) return;
    this.apron.reject(entry.id, reason).subscribe({
      next: () => {
        this.rejectingId.set(null);
        this.snack.open('Rejeté', 'OK', { duration: 1800 });
        this.load();
      },
      error: (e) => this.snack.open(e?.error?.detail ?? 'Action impossible', 'Fermer', { duration: 5000 }),
    });
  }
}
