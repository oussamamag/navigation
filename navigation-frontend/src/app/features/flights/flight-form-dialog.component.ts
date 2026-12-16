import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { FlightDetail, FlightPayload, FLIGHT_STATUSES, Reference } from './flights.models';

export interface FlightFormData {
  mode: 'create' | 'edit';
  airlines: Reference[];
  aircraftTypes: Reference[];
  airports: Reference[];
  flight?: FlightDetail;
}

/** Times are handled as UTC (datetime-local value ↔ ISO instant). */
function toLocal(iso: string | null | undefined): string {
  return iso ? iso.slice(0, 16) : '';
}
function toIso(local: string): string | null {
  return local ? `${local}:00Z` : null;
}

@Component({
  selector: 'app-flight-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
  ],
  templateUrl: './flight-form-dialog.component.html',
  styleUrl: './flight-form-dialog.component.scss',
})
export class FlightFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<FlightFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<FlightFormDialogComponent>);

  readonly isCreate = this.data.mode === 'create';
  readonly statuses = FLIGHT_STATUSES;

  readonly form = this.fb.nonNullable.group({
    flightNumber: [this.data.flight?.flight.flightNumber ?? '', [Validators.required]],
    airlineCode: [this.data.flight?.flight.airlineCode ?? '', [Validators.required]],
    aircraftTypeCode: [this.data.flight?.flight.aircraftTypeCode ?? '', [Validators.required]],
    originCode: [this.data.flight?.flight.originCode ?? '', [Validators.required]],
    destinationCode: [this.data.flight?.flight.destinationCode ?? '', [Validators.required]],
    scheduledDeparture: [toLocal(this.data.flight?.flight.scheduledDeparture)],
    scheduledArrival: [toLocal(this.data.flight?.flight.scheduledArrival)],
    actualDeparture: [toLocal(this.data.flight?.flight.actualDeparture)],
    actualArrival: [toLocal(this.data.flight?.flight.actualArrival)],
    runway: [this.data.flight?.flight.runway ?? ''],
    status: [this.data.flight?.flight.status ?? 'SCHEDULED'],
    remarks: [this.data.flight?.remarks ?? ''],
  });

  save(): void {
    if (this.form.invalid) {
      return;
    }
    const v = this.form.getRawValue();
    const payload: FlightPayload = {
      flightNumber: v.flightNumber,
      airlineCode: v.airlineCode,
      aircraftTypeCode: v.aircraftTypeCode,
      originCode: v.originCode,
      destinationCode: v.destinationCode,
      scheduledDeparture: toIso(v.scheduledDeparture),
      scheduledArrival: toIso(v.scheduledArrival),
      actualDeparture: toIso(v.actualDeparture),
      actualArrival: toIso(v.actualArrival),
      runway: v.runway || null,
      status: v.status,
      remarks: v.remarks || null,
    };
    this.ref.close(payload);
  }
}
