import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MedicalVisitPayload } from './agents.models';

/** Adds a medical fitness check ("visite médicale") for an agent. Append-only — no edit mode. */
@Component({
  selector: 'app-medical-visit-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  templateUrl: './medical-visit-form-dialog.component.html',
  styleUrl: './medical-visit-form-dialog.component.scss',
})
export class MedicalVisitFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject(MatDialogRef<MedicalVisitFormDialogComponent>);
  // Allows a future "with prefilled data" use without changing the component's shape.
  readonly data = inject(MAT_DIALOG_DATA, { optional: true });

  readonly form = this.fb.nonNullable.group({
    visitDate: ['', [Validators.required]],
    examiner: [''],
    result: ['APTE' as const, [Validators.required]],
    restrictions: [''],
    nextDueDate: [''],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    const payload: MedicalVisitPayload = {
      visitDate: v.visitDate,
      examiner: v.examiner || null,
      result: v.result,
      restrictions: v.restrictions || null,
      nextDueDate: v.nextDueDate || null,
    };
    this.ref.close(payload);
  }
}
