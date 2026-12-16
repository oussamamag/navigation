import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import {
  ConfirmDialogComponent,
  ConfirmData,
} from '../../shared/confirm-dialog/confirm-dialog.component';
import { FlightFormDialogComponent, FlightFormData } from './flight-form-dialog.component';
import { FlightStatusBadgeComponent } from './flight-status-badge.component';
import { FlightDetail, Reference } from './flights.models';
import { FlightsService } from './flights.service';
import { StatusChangeDialogComponent } from './status-change-dialog.component';

@Component({
  selector: 'app-flight-detail',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    RouterLink,
    FlightStatusBadgeComponent,
    MatCardModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './flight-detail.component.html',
  styleUrl: './flight-detail.component.scss',
})
export class FlightDetailComponent implements OnInit {
  private readonly api = inject(FlightsService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly detail = signal<FlightDetail | null>(null);
  readonly loading = signal(true);
  readonly canUpdate = this.auth.hasPermission('FLIGHTS:UPDATE');
  readonly canDelete = this.auth.hasPermission('FLIGHTS:DELETE');

  newEvent = '';
  private airlines: Reference[] = [];
  private aircraftTypes: Reference[] = [];
  private airports: Reference[] = [];
  private id!: string;

  ngOnInit(): void {
    this.id = this.route.snapshot.paramMap.get('id')!;
    this.api.airlines().subscribe((a) => (this.airlines = a));
    this.api.aircraftTypes().subscribe((t) => (this.aircraftTypes = t));
    this.api.airports().subscribe((a) => (this.airports = a));
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.get(this.id).subscribe({
      next: (d) => {
        this.detail.set(d);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.snack.open('Vol introuvable', 'Fermer', { duration: 4000 });
        this.router.navigate(['/flights']);
      },
    });
  }

  edit(): void {
    const data: FlightFormData = {
      mode: 'edit',
      airlines: this.airlines,
      aircraftTypes: this.aircraftTypes,
      airports: this.airports,
      flight: this.detail()!,
    };
    this.dialog.open(FlightFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.update(this.id, payload).subscribe({
          next: () => this.done('Vol mis à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  changeStatus(): void {
    this.dialog
      .open(StatusChangeDialogComponent, { data: { current: this.detail()!.flight.status } })
      .afterClosed()
      .subscribe((res) => {
        if (res) {
          this.api.changeStatus(this.id, res.status, res.note).subscribe({
            next: () => this.done('Statut mis à jour'),
            error: (e) => this.fail(e),
          });
        }
      });
  }

  addEvent(): void {
    const desc = this.newEvent.trim();
    if (!desc) return;
    this.newEvent = '';
    this.api.addEvent(this.id, 'OBSERVATION', desc).subscribe({
      next: () => this.done('Événement ajouté'),
      error: (e) => this.fail(e),
    });
  }

  remove(): void {
    const f = this.detail()!.flight;
    const confirm: ConfirmData = {
      title: 'Supprimer le vol',
      message: `Supprimer le vol « ${f.flightNumber} » et son historique ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.delete(this.id).subscribe({
          next: () => {
            this.snack.open('Vol supprimé', 'OK', { duration: 2000 });
            this.router.navigate(['/flights']);
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  private done(message: string): void {
    this.snack.open(message, 'OK', { duration: 2000 });
    this.load();
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
