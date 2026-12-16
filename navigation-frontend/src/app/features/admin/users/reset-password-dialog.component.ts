import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

/** Sets a new password for a user. Closes with the new password string. */
@Component({
  selector: 'app-reset-password-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
  ],
  template: `
    <h2 mat-dialog-title>Réinitialiser le mot de passe</h2>
    <mat-dialog-content>
      <p class="target">Utilisateur : <strong>{{ username }}</strong></p>
      <mat-form-field appearance="outline" class="full">
        <mat-label>Nouveau mot de passe</mat-label>
        <input matInput type="password" [formControl]="password" autocomplete="new-password" />
        @if (password.hasError('minlength')) {
          <mat-error>8 caractères minimum</mat-error>
        }
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" [disabled]="password.invalid" (click)="save()">
        Enregistrer
      </button>
    </mat-dialog-actions>
  `,
  styles: [
    `.full { width: 100%; min-width: 320px; }
     .target { margin: 0 0 8px; color: var(--navigation-text-2); font-size: 13px; }
     @media (max-width: 600px) { .full { min-width: 0; } }`,
  ],
})
export class ResetPasswordDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject(MatDialogRef<ResetPasswordDialogComponent>);
  readonly username = inject<{ username: string }>(MAT_DIALOG_DATA).username;

  readonly password = this.fb.nonNullable.control('', [
    Validators.required,
    Validators.minLength(8),
  ]);

  save(): void {
    if (this.password.valid) {
      this.ref.close(this.password.value);
    }
  }
}
