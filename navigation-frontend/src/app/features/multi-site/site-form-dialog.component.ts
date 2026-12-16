import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { Site, SitePayload } from './multi-site.models';

export interface SiteFormData {
  mode: 'create' | 'edit';
  site?: Site;
}

/** Create / edit a site. Emits a {@link SitePayload} on save, or nothing on cancel. */
@Component({
  selector: 'app-site-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSlideToggleModule,
    MatButtonModule,
  ],
  templateUrl: './site-form-dialog.component.html',
  styleUrl: './site-form-dialog.component.scss',
})
export class SiteFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<SiteFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<SiteFormDialogComponent>);

  readonly isCreate = this.data.mode === 'create';

  readonly form = this.fb.nonNullable.group({
    code: [this.data.site?.code ?? '', [Validators.required, Validators.maxLength(16)]],
    name: [this.data.site?.name ?? '', [Validators.required, Validators.maxLength(120)]],
    icaoCode: [this.data.site?.icaoCode ?? '', [Validators.maxLength(8)]],
    city: [this.data.site?.city ?? ''],
    country: [this.data.site?.country ?? ''],
    timezone: [this.data.site?.timezone ?? 'UTC'],
    latitude: this.fb.control<number | null>(this.data.site?.latitude ?? null, [
      Validators.min(-90),
      Validators.max(90),
    ]),
    longitude: this.fb.control<number | null>(this.data.site?.longitude ?? null, [
      Validators.min(-180),
      Validators.max(180),
    ]),
    active: [this.data.site?.active ?? true],
  });

  save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    const payload: SitePayload = {
      code: v.code.trim(),
      name: v.name.trim(),
      icaoCode: v.icaoCode.trim() || null,
      city: v.city.trim() || null,
      country: v.country.trim() || null,
      timezone: v.timezone.trim() || 'UTC',
      latitude: v.latitude,
      longitude: v.longitude,
      active: v.active,
    };
    this.ref.close(payload);
  }
}
