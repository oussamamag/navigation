import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTableModule } from '@angular/material/table';
import { Router } from '@angular/router';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { ExpiringCertification } from './agents.models';
import { AgentsService } from './agents.service';
import { ExpiryBadgeComponent } from './expiry-badge.component';

@Component({
  selector: 'app-certifications-overview',
  standalone: true,
  imports: [
    PageHeaderComponent,
    ExpiryBadgeComponent,
    MatCardModule,
    MatTableModule,
    MatIconModule,
    MatButtonToggleModule,
    MatProgressBarModule,
  ],
  templateUrl: './certifications-overview.component.html',
  styleUrl: './certifications-overview.component.scss',
})
export class CertificationsOverviewComponent implements OnInit {
  private readonly api = inject(AgentsService);
  private readonly router = inject(Router);

  readonly rows = signal<ExpiringCertification[]>([]);
  readonly loading = signal(true);
  readonly days = signal(30);
  readonly columns = ['matricule', 'agentName', 'type', 'expiryDate', 'status'];

  ngOnInit(): void {
    this.load(30);
  }

  load(days: number): void {
    this.days.set(days);
    this.loading.set(true);
    this.api.expiring(days).subscribe({
      next: (r) => {
        this.rows.set(r);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  openAgent(row: ExpiringCertification): void {
    this.router.navigate(['/agents', row.agentId]);
  }
}
