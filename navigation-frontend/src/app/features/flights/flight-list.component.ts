import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { Router } from '@angular/router';
import { Subject, debounceTime } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { FlightFormDialogComponent, FlightFormData } from './flight-form-dialog.component';
import { FlightStatusBadgeComponent } from './flight-status-badge.component';
import { FLIGHT_STATUSES, Flight, FlightFilters, Reference } from './flights.models';
import { FlightsService } from './flights.service';

@Component({
  selector: 'app-flight-list',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    FlightStatusBadgeComponent,
    MatCardModule,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './flight-list.component.html',
  styleUrl: './flight-list.component.scss',
})
export class FlightListComponent implements OnInit {
  private readonly api = inject(FlightsService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);

  readonly flights = signal<Flight[]>([]);
  readonly total = signal(0);
  readonly loading = signal(true);
  readonly airlines = signal<Reference[]>([]);
  readonly columns = ['flightNumber', 'airline', 'aircraft', 'route', 'departure', 'arrival', 'status'];
  readonly statuses = FLIGHT_STATUSES;

  readonly canCreate = this.auth.hasPermission('FLIGHTS:CREATE');
  readonly canExport = this.auth.hasPermission('FLIGHTS:EXPORT');

  filters: FlightFilters = { flightNumber: '', status: '', airlineCode: '' };
  pageIndex = 0;
  pageSize = 25;

  private aircraftTypes: Reference[] = [];
  private airports: Reference[] = [];
  private readonly search$ = new Subject<void>();

  ngOnInit(): void {
    this.api.airlines().subscribe((a) => this.airlines.set(a));
    this.api.aircraftTypes().subscribe((t) => (this.aircraftTypes = t));
    this.api.airports().subscribe((a) => (this.airports = a));
    this.search$.pipe(debounceTime(300)).subscribe(() => {
      this.pageIndex = 0;
      this.reload();
    });
    this.reload();
  }

  reload(): void {
    this.loading.set(true);
    this.api.search(this.filters, this.pageIndex, this.pageSize).subscribe({
      next: (p) => {
        this.flights.set(p.content);
        this.total.set(p.total);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  onSearch(): void {
    this.search$.next();
  }

  onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.pageSize = e.pageSize;
    this.reload();
  }

  open(flight: Flight): void {
    this.router.navigate(['/flights', flight.id]);
  }

  exportCsv(): void {
    this.api.exportCsv(this.filters);
  }

  exportPdf(): void {
    this.api.exportPdf(this.filters);
  }

  exportExcel(): void {
    this.api.exportExcel(this.filters);
  }

  create(): void {
    const data: FlightFormData = {
      mode: 'create',
      airlines: this.airlines(),
      aircraftTypes: this.aircraftTypes,
      airports: this.airports,
    };
    this.dialog.open(FlightFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.create(payload).subscribe({
          next: (d) => {
            this.snack.open('Vol créé', 'OK', { duration: 2000 });
            this.router.navigate(['/flights', d.flight.id]);
          },
          error: (e) => this.snack.open(e?.error?.detail ?? 'Création impossible', 'Fermer', { duration: 5000 }),
        });
      }
    });
  }
}
