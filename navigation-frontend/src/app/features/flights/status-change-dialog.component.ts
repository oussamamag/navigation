import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { FLIGHT_STATUSES, FlightStatus } from './flights.models';

/** Change a flight's status with an optional note. Closes with { status, note }. */
@Component({
  selector: 'app-status-change-dialog',
  standalone: true,
  imports: [
    FormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  template: `
    <h2 mat-dialog-title>Changer le statut</h2>
    <mat-dialog-content>
      <div class="form">
        <mat-form-field appearance="outline">
          <mat-label>Statut</mat-label>
          <mat-select [(ngModel)]="status">
            @for (s of statuses; track s) { <mat-option [value]="s">{{ s }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Note (facultative)</mat-label>
          <input matInput [(ngModel)]="note" placeholder="Motif…" />
        </mat-form-field>
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" (click)="save()">Appliquer</button>
    </mat-dialog-actions>
  `,
  styles: [`.form { display: flex; flex-direction: column; gap: 4px; min-width: 340px; padding-top: 8px; } mat-form-field { width: 100%; }`],
})
export class StatusChangeDialogComponent {
  private readonly ref = inject(MatDialogRef<StatusChangeDialogComponent>);
  readonly statuses = FLIGHT_STATUSES;
  status: FlightStatus = inject<{ current: FlightStatus }>(MAT_DIALOG_DATA).current;
  note = '';

  save(): void {
    this.ref.close({ status: this.status, note: this.note.trim() || null });
  }
}
