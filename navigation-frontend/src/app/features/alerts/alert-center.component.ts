import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { Alert, AlertStatus, AlertType } from './alerts.models';
import { AlertsService } from './alerts.service';

const TYPE_ICON: Record<AlertType, string> = {
  CERT_EXPIRED: 'event_busy',
  CERT_EXPIRING: 'verified',
  FLIGHT_DELAYED: 'schedule',
  FLIGHT_CANCELLED: 'cancel',
  APRON_INCIDENT: 'warning',
  APRON_COORDINATION: 'forward_to_inbox',
  MEDICAL_VISIT_DUE: 'medical_services',
  DOCUMENT_RETENTION_DUE: 'archive',
};

@Component({
  selector: 'app-alert-center',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatProgressBarModule,
    MatSnackBarModule,
  ],
  templateUrl: './alert-center.component.html',
  styleUrl: './alert-center.component.scss',
})
export class AlertCenterComponent implements OnInit {
  private readonly api = inject(AlertsService);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly alerts = signal<Alert[]>([]);
  readonly loading = signal(true);
  readonly canManage = this.auth.hasPermission('ALERTS:MANAGE');

  status: AlertStatus | '' = 'OPEN';

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.api.list(this.status).subscribe({
      next: (p) => {
        this.alerts.set(p.content);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  refresh(): void {
    this.api.refresh().subscribe({
      next: (r) => {
        this.snack.open(
          r.created > 0 ? `${r.created} nouvelle(s) alerte(s)` : 'Aucune nouvelle alerte',
          'OK',
          { duration: 2500 },
        );
        this.load();
      },
      error: () => this.snack.open('Actualisation impossible', 'Fermer', { duration: 4000 }),
    });
  }

  acknowledge(alert: Alert): void {
    this.api.acknowledge(alert.id).subscribe({
      next: () => this.load(),
      error: (e) => this.snack.open(e?.error?.detail ?? 'Impossible', 'Fermer', { duration: 4000 }),
    });
  }

  icon(type: AlertType): string {
    return TYPE_ICON[type];
  }

  sevClass(alert: Alert): string {
    return alert.severity.toLowerCase();
  }
}
