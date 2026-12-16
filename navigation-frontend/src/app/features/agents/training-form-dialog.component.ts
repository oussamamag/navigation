import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { TrainingPayload } from './agents.models';

/** Adds a training record ("formation") for an agent. */
@Component({
  selector: 'app-training-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  templateUrl: './training-form-dialog.component.html',
  styleUrl: './training-form-dialog.component.scss',
})
export class TrainingFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  private readonly ref = inject(MatDialogRef<TrainingFormDialogComponent>);

  readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required]],
    provider: [''],
    completionDate: ['', [Validators.required]],
    durationHours: [null as number | null],
    outcome: ['REUSSI' as const, [Validators.required]],
    certificateReference: [''],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    const payload: TrainingPayload = {
      title: v.title,
      provider: v.provider || null,
      completionDate: v.completionDate,
      durationHours: v.durationHours,
      outcome: v.outcome,
      certificateReference: v.certificateReference || null,
    };
    this.ref.close(payload);
  }
}
