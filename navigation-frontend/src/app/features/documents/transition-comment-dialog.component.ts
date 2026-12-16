import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

export interface TransitionCommentData {
  title: string;
  confirmLabel: string;
  /** When true the comment is mandatory (used for REJECT). */
  requireComment: boolean;
  hint?: string;
  danger?: boolean;
}

/**
 * Collects an optional (or, for a rejection, required) comment for a validation transition.
 * Closes with the trimmed comment string, or {@code undefined} if cancelled.
 */
@Component({
  selector: 'app-transition-comment-dialog',
  standalone: true,
  imports: [FormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>{{ data.title }}</h2>
    <mat-dialog-content>
      <mat-form-field appearance="outline" class="comment">
        <mat-label>{{ data.requireComment ? 'Motif (obligatoire)' : 'Commentaire (optionnel)' }}</mat-label>
        <textarea matInput [(ngModel)]="comment" rows="3" [placeholder]="data.hint ?? ''"></textarea>
      </mat-form-field>
      @if (error) { <div class="err">{{ error }}</div> }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button
        mat-flat-button
        [color]="data.danger ? 'warn' : 'primary'"
        (click)="confirm()"
      >
        {{ data.confirmLabel }}
      </button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .comment { width: 100%; min-width: 420px; }
      .err { color: var(--navigation-danger); font-size: 12px; }
      @media (max-width: 600px) {
        .comment { min-width: 0; }
      }
    `,
  ],
})
export class TransitionCommentDialogComponent {
  readonly data = inject<TransitionCommentData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<TransitionCommentDialogComponent>);
  comment = '';
  error: string | null = null;

  confirm(): void {
    const value = this.comment.trim();
    if (this.data.requireComment && value.length === 0) {
      this.error = 'Un motif est requis.';
      return;
    }
    this.ref.close(value.length ? value : null);
  }
}
