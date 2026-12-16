import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { AdminUser, RoleInfo } from './user-admin.models';

export interface UserFormData {
  mode: 'create' | 'edit';
  roles: RoleInfo[];
  user?: AdminUser;
}

/** Create or edit a user. On save, closes with the request payload (shape depends on mode). */
@Component({
  selector: 'app-user-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatSlideToggleModule,
    MatButtonModule,
  ],
  templateUrl: './user-form-dialog.component.html',
  styleUrl: './user-form-dialog.component.scss',
})
export class UserFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<UserFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<UserFormDialogComponent>);

  readonly isCreate = this.data.mode === 'create';
  readonly submitted = signal(false);

  readonly form = this.fb.nonNullable.group({
    username: [{ value: this.data.user?.username ?? '', disabled: !this.isCreate }, [
      Validators.required,
      Validators.minLength(3),
    ]],
    email: [this.data.user?.email ?? '', [Validators.required, Validators.email]],
    password: ['', this.isCreate ? [Validators.required, Validators.minLength(8)] : []],
    roleCodes: [this.data.user?.roles ?? [], [Validators.required]],
    enabled: [this.data.user?.enabled ?? true],
  });

  save(): void {
    this.submitted.set(true);
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    if (this.isCreate) {
      this.ref.close({
        username: v.username,
        email: v.email,
        password: v.password,
        roleCodes: v.roleCodes,
        enabled: v.enabled,
      });
    } else {
      this.ref.close({ email: v.email, roleCodes: v.roleCodes, enabled: v.enabled });
    }
  }
}
