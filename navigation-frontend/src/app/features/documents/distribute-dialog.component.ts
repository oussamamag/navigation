import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { DistributeRequest, DistributionTargetType } from './documents.models';

interface TargetRow {
  targetType: DistributionTargetType;
  targetRef: string;
}

/** Collects distribution targets (role / service / user). Closes with a {@link DistributeRequest}. */
@Component({
  selector: 'app-distribute-dialog',
  standalone: true,
  imports: [
    FormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
  ],
  template: `
    <h2 mat-dialog-title>Distribuer le document</h2>
    <mat-dialog-content>
      <div class="targets">
        @for (row of rows(); track $index) {
          <div class="target-row">
            <mat-form-field appearance="outline" class="type">
              <mat-label>Cible</mat-label>
              <mat-select [(ngModel)]="row.targetType">
                <mat-option value="ROLE">Rôle</mat-option>
                <mat-option value="SERVICE">Service</mat-option>
                <mat-option value="USER">Utilisateur</mat-option>
              </mat-select>
            </mat-form-field>
            <mat-form-field appearance="outline" class="ref">
              <mat-label>{{ refLabel(row.targetType) }}</mat-label>
              <input matInput [(ngModel)]="row.targetRef" [placeholder]="refPlaceholder(row.targetType)" />
            </mat-form-field>
            <button mat-icon-button type="button" (click)="remove($index)" [disabled]="rows().length === 1">
              <mat-icon>delete</mat-icon>
            </button>
          </div>
        }
        <button mat-stroked-button type="button" (click)="add()">
          <mat-icon>add</mat-icon> Ajouter une cible
        </button>
      </div>
      <mat-form-field appearance="outline" class="note">
        <mat-label>Note (optionnelle)</mat-label>
        <input matInput [(ngModel)]="note" placeholder="À lire avant le 20/07" />
      </mat-form-field>
      @if (error()) { <div class="err">{{ error() }}</div> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" (click)="save()">Distribuer</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .targets { display: flex; flex-direction: column; gap: 4px; min-width: 460px; }
      .target-row { display: flex; align-items: center; gap: 10px; }
      .target-row .type { width: 150px; }
      .target-row .ref { flex: 1; }
      .note { width: 100%; margin-top: 6px; }
      .err { color: var(--navigation-danger); font-size: 12px; }
      @media (max-width: 600px) {
        .targets { min-width: 0; }
        .target-row { flex-wrap: wrap; }
        .target-row .type, .target-row .ref { width: 100%; flex: 1 1 100%; }
      }
    `,
  ],
})
export class DistributeDialogComponent {
  private readonly ref = inject(MatDialogRef<DistributeDialogComponent>);
  readonly rows = signal<TargetRow[]>([{ targetType: 'ROLE', targetRef: '' }]);
  readonly error = signal<string | null>(null);
  note = '';

  add(): void {
    this.rows.update((r) => [...r, { targetType: 'ROLE', targetRef: '' }]);
  }

  remove(index: number): void {
    this.rows.update((r) => r.filter((_, i) => i !== index));
  }

  refLabel(type: DistributionTargetType): string {
    return type === 'ROLE' ? 'Code rôle' : type === 'SERVICE' ? 'Code service' : 'Login';
  }

  refPlaceholder(type: DistributionTargetType): string {
    return type === 'ROLE' ? 'ATC' : type === 'SERVICE' ? 'TWR' : 'jdoe';
  }

  save(): void {
    const targets = this.rows()
      .map((r) => ({ targetType: r.targetType, targetRef: r.targetRef.trim() }))
      .filter((r) => r.targetRef.length > 0);
    if (targets.length === 0) {
      this.error.set('Ajoutez au moins une cible.');
      return;
    }
    const request: DistributeRequest = { targets, note: this.note.trim() || null };
    this.ref.close(request);
  }
}
