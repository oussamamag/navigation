import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';

/** Uploads a new version of an existing document. Closes with { file, note }. */
@Component({
  selector: 'app-add-version-dialog',
  standalone: true,
  imports: [
    FormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
  ],
  template: `
    <h2 mat-dialog-title>Nouvelle version</h2>
    <mat-dialog-content>
      <div class="file-row">
        <button mat-stroked-button type="button" (click)="fileInput.click()">
          <mat-icon>attach_file</mat-icon> Choisir un fichier
        </button>
        <span class="file-name">{{ file()?.name || 'Aucun fichier' }}</span>
        <input #fileInput type="file" hidden (change)="onFile($event)" />
      </div>
      <mat-form-field appearance="outline" class="note">
        <mat-label>Note de version</mat-label>
        <input matInput [(ngModel)]="note" placeholder="Révision, motif…" />
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" [disabled]="!file()" (click)="save()">Déposer</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .file-row { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; margin: 8px 0 4px; min-width: 380px; }
      .file-name { font-size: 13px; color: var(--navigation-text-2); word-break: break-word; }
      .note { width: 100%; }
      @media (max-width: 600px) {
        .file-row { min-width: 0; flex-direction: column; align-items: stretch; }
        .file-row button { width: 100%; }
      }
    `,
  ],
})
export class AddVersionDialogComponent {
  private readonly ref = inject(MatDialogRef<AddVersionDialogComponent>);
  readonly file = signal<File | null>(null);
  note = '';

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
  }

  save(): void {
    if (this.file()) {
      this.ref.close({ file: this.file(), note: this.note.trim() || null });
    }
  }
}
