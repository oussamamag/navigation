import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';

/** Uploads the justificatif (supporting document) for a certification. Closes with the File. */
@Component({
  selector: 'app-attachment-upload-dialog',
  standalone: true,
  imports: [MatDialogModule, MatButtonModule, MatIconModule],
  template: `
    <h2 mat-dialog-title>Joindre un justificatif</h2>
    <mat-dialog-content>
      <div class="file-row">
        <button mat-stroked-button type="button" (click)="fileInput.click()">
          <mat-icon>attach_file</mat-icon> Choisir un fichier
        </button>
        <span class="file-name">{{ file()?.name || 'Aucun fichier' }}</span>
        <input #fileInput type="file" hidden (change)="onFile($event)" />
      </div>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" [disabled]="!file()" (click)="save()">Joindre</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .file-row { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; margin: 8px 0 4px; min-width: 380px; }
      .file-name { font-size: 13px; color: var(--navigation-text-2); word-break: break-word; }
      @media (max-width: 600px) {
        .file-row { min-width: 0; flex-direction: column; align-items: stretch; }
        .file-row button { width: 100%; }
      }
    `,
  ],
})
export class AttachmentUploadDialogComponent {
  private readonly ref = inject(MatDialogRef<AttachmentUploadDialogComponent>);
  readonly file = signal<File | null>(null);

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
  }

  save(): void {
    if (this.file()) {
      this.ref.close(this.file());
    }
  }
}
