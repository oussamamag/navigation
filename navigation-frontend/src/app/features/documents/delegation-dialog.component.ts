import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatNativeDateModule } from '@angular/material/core';
import { MatDatepickerModule } from '@angular/material/datepicker';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { DelegationRequest } from './documents.models';

/**
 * Collects a validation delegation (delegate login + date window + note). Closes with a
 * {@link DelegationRequest} or {@code undefined} on cancel. Dates are emitted as ISO {@code yyyy-MM-dd}.
 */
@Component({
  selector: 'app-delegation-dialog',
  standalone: true,
  imports: [
    FormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatDatepickerModule,
    MatNativeDateModule,
    MatButtonModule,
    MatIconModule,
  ],
  template: `
    <h2 mat-dialog-title>Déléguer la validation</h2>
    <mat-dialog-content>
      <mat-form-field appearance="outline" class="full">
        <mat-label>Login du délégataire</mat-label>
        <input matInput [(ngModel)]="delegate" placeholder="jdoe" />
      </mat-form-field>
      <div class="dates">
        <mat-form-field appearance="outline">
          <mat-label>Du</mat-label>
          <input matInput [matDatepicker]="fromPicker" [(ngModel)]="fromDate" />
          <mat-datepicker-toggle matSuffix [for]="fromPicker"></mat-datepicker-toggle>
          <mat-datepicker #fromPicker></mat-datepicker>
        </mat-form-field>
        <mat-form-field appearance="outline">
          <mat-label>Au (optionnel)</mat-label>
          <input matInput [matDatepicker]="toPicker" [(ngModel)]="toDate" />
          <mat-datepicker-toggle matSuffix [for]="toPicker"></mat-datepicker-toggle>
          <mat-datepicker #toPicker></mat-datepicker>
        </mat-form-field>
      </div>
      <mat-form-field appearance="outline" class="full">
        <mat-label>Note (optionnelle)</mat-label>
        <input matInput [(ngModel)]="note" placeholder="Absence du 15 au 20/07" />
      </mat-form-field>
      @if (error()) { <div class="err">{{ error() }}</div> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" (click)="save()">Déléguer</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .full { width: 100%; min-width: 440px; }
      .dates { display: flex; gap: 12px; }
      .dates mat-form-field { flex: 1; }
      .err { color: var(--navigation-danger); font-size: 12px; }
      @media (max-width: 600px) {
        .full { min-width: 0; }
        .dates { flex-direction: column; }
      }
    `,
  ],
})
export class DelegationDialogComponent {
  private readonly ref = inject(MatDialogRef<DelegationDialogComponent>);
  delegate = '';
  fromDate: Date | null = new Date();
  toDate: Date | null = null;
  note = '';
  readonly error = signal<string | null>(null);

  save(): void {
    const login = this.delegate.trim();
    if (!login) {
      this.error.set('Indiquez le login du délégataire.');
      return;
    }
    if (!this.fromDate) {
      this.error.set('Indiquez une date de début.');
      return;
    }
    if (this.toDate && this.toDate < this.fromDate) {
      this.error.set('La date de fin précède la date de début.');
      return;
    }
    const request: DelegationRequest = {
      delegateLogin: login,
      fromDate: this.iso(this.fromDate),
      toDate: this.toDate ? this.iso(this.toDate) : null,
      note: this.note.trim() || null,
    };
    this.ref.close(request);
  }

  private iso(d: Date): string {
    const y = d.getFullYear();
    const m = `${d.getMonth() + 1}`.padStart(2, '0');
    const day = `${d.getDate()}`.padStart(2, '0');
    return `${y}-${m}-${day}`;
  }
}
