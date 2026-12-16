import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { CertificationPayload, CertTypeInfo, Certification } from './agents.models';

export interface CertFormData {
  types: CertTypeInfo[];
  certification?: Certification;
}

@Component({
  selector: 'app-certification-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  templateUrl: './certification-form-dialog.component.html',
  styleUrl: './certification-form-dialog.component.scss',
})
export class CertificationFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<CertFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<CertificationFormDialogComponent>);

  readonly isEdit = !!this.data.certification;

  readonly form = this.fb.nonNullable.group({
    typeCode: [this.data.certification?.typeCode ?? '', [Validators.required]],
    reference: [this.data.certification?.reference ?? ''],
    issueDate: [this.data.certification?.issueDate ?? ''],
    expiryDate: [this.data.certification?.expiryDate ?? ''],
    notes: [this.data.certification?.notes ?? ''],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    const payload: CertificationPayload = {
      typeCode: v.typeCode,
      reference: v.reference || null,
      issueDate: v.issueDate || null,
      expiryDate: v.expiryDate || null,
      notes: v.notes || null,
    };
    this.ref.close(payload);
  }
}
