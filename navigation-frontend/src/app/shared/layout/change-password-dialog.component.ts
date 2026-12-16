import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

/** SPEC §9.1 self-service password change. Closes with {currentPassword, newPassword} or nothing. */
@Component({
  selector: 'app-change-password-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule],
  template: `
    <h2 mat-dialog-title>Changer mon mot de passe</h2>
    <mat-dialog-content>
      <mat-form-field appearance="outline" class="full">
        <mat-label>Mot de passe actuel</mat-label>
        <input matInput type="password" [formControl]="currentPassword" autocomplete="current-password" />
      </mat-form-field>
      <mat-form-field appearance="outline" class="full">
        <mat-label>Nouveau mot de passe</mat-label>
        <input matInput type="password" [formControl]="newPassword" autocomplete="new-password" />
        @if (newPassword.hasError('minlength')) {
          <mat-error>8 caractères minimum</mat-error>
        }
      </mat-form-field>
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" [disabled]="form.invalid" (click)="save()">
        Enregistrer
      </button>
    </mat-dialog-actions>
  `,
  styles: [
    `.full { width: 100%; min-width: 320px; display: block; }
     .dialog-error { color: #c53b3b; font-size: 12.5px; margin: 4px 0 0; }
     @media (max-width: 600px) { .full { min-width: 0; } }`,
  ],
})
export class ChangePasswordDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly ref = inject(MatDialogRef<ChangePasswordDialogComponent>);

  readonly currentPassword = this.fb.nonNullable.control('', [Validators.required]);
  readonly newPassword = this.fb.nonNullable.control('', [Validators.required, Validators.minLength(8)]);
  readonly form = this.fb.group({ currentPassword: this.currentPassword, newPassword: this.newPassword });

  save(): void {
    if (this.form.valid) {
      this.ref.close({
        currentPassword: this.currentPassword.value,
        newPassword: this.newPassword.value,
      });
    }
  }
}
