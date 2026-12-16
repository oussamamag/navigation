import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { CategoryEntry, CertificationTypeEntry } from './reference-data.models';

export interface CategoryFormData {
  mode: 'create' | 'edit';
  /** Whether this form edits a document category or a certification type (adds validityMonths). */
  kind: 'document-category' | 'certification-type';
  entry?: CategoryEntry | CertificationTypeEntry;
}

/**
 * Create/edit dialog shared by document categories and certification types (SPEC §9.3): both are
 * a simple (code, name[, validityMonths]) lookup row. The code is immutable once created — a
 * disabled field in edit mode — matching the backend, which never accepts a code change on update.
 */
@Component({
  selector: 'app-category-form-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatButtonModule],
  templateUrl: './category-form-dialog.component.html',
  styleUrl: './category-form-dialog.component.scss',
})
export class CategoryFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<CategoryFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<CategoryFormDialogComponent>);

  readonly isCreate = this.data.mode === 'create';
  readonly isCertificationType = this.data.kind === 'certification-type';
  readonly submitted = signal(false);

  private readonly certEntry = this.isCertificationType
    ? (this.data.entry as CertificationTypeEntry | undefined)
    : undefined;

  readonly form = this.fb.nonNullable.group({
    code: [
      { value: this.data.entry?.code ?? '', disabled: !this.isCreate },
      [Validators.required, Validators.pattern(/^[A-Z0-9_]{2,32}$/)],
    ],
    name: [this.data.entry?.name ?? '', [Validators.required, Validators.maxLength(120)]],
    validityMonths: [
      this.certEntry?.validityMonths ?? null,
      this.isCertificationType ? [Validators.required, Validators.min(1), Validators.max(600)] : [],
    ],
  });

  save(): void {
    this.submitted.set(true);
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    if (this.isCreate) {
      this.ref.close(
        this.isCertificationType
          ? { code: v.code, name: v.name, validityMonths: v.validityMonths }
          : { code: v.code, name: v.name },
      );
    } else {
      this.ref.close(
        this.isCertificationType
          ? { name: v.name, validityMonths: v.validityMonths }
          : { name: v.name },
      );
    }
  }
}
