import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { AgentDetail, AgentPayload, ServiceInfo } from './agents.models';

export interface AgentFormData {
  mode: 'create' | 'edit';
  services: ServiceInfo[];
  agent?: AgentDetail;
}

@Component({
  selector: 'app-agent-form-dialog',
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
  templateUrl: './agent-form-dialog.component.html',
  styleUrl: './agent-form-dialog.component.scss',
})
export class AgentFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<AgentFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<AgentFormDialogComponent>);

  readonly isCreate = this.data.mode === 'create';

  readonly form = this.fb.nonNullable.group({
    matricule: [this.data.agent?.matricule ?? '', [Validators.required, Validators.maxLength(32)]],
    firstName: [this.data.agent?.firstName ?? '', [Validators.required]],
    lastName: [this.data.agent?.lastName ?? '', [Validators.required]],
    jobFunction: [this.data.agent?.jobFunction ?? ''],
    grade: [this.data.agent?.grade ?? ''],
    email: [this.data.agent?.email ?? '', [Validators.email]],
    serviceCode: [this.data.agent?.serviceCode ?? ''],
    active: [this.data.agent?.active ?? true],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    const payload: AgentPayload = {
      matricule: v.matricule,
      firstName: v.firstName,
      lastName: v.lastName,
      jobFunction: v.jobFunction || null,
      grade: v.grade || null,
      email: v.email || null,
      serviceCode: v.serviceCode || null,
      active: v.active,
    };
    this.ref.close(payload);
  }
}
