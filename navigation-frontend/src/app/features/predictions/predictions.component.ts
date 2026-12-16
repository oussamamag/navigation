import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { ColumnChartComponent } from '../statistics/column-chart.component';
import { CategoryCount } from '../statistics/statistics.models';
import {
  DelayRiskForecast,
  ForecastRequest,
  PredictionRun,
  TrafficForecast,
} from './predictions.models';
import { PredictionsService } from './predictions.service';

/**
 * Prévisions IA — advisory traffic & delay forecasting (SPEC §3.10 Phase 3). Governance (SPEC §6.2):
 * a prominent non-binding banner, the method + input window and confidence are always shown, and a
 * recent-runs list makes every forecast traceable. The AI here is a decision aid, never a decider.
 */
@Component({
  selector: 'app-predictions',
  standalone: true,
  imports: [
    FormsModule,
    DatePipe,
    PageHeaderComponent,
    ColumnChartComponent,
    MatCardModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './predictions.component.html',
  styleUrl: './predictions.component.scss',
})
export class PredictionsComponent implements OnInit {
  private readonly api = inject(PredictionsService);

  readonly traffic = signal<TrafficForecast | null>(null);
  readonly delayRisk = signal<DelayRiskForecast | null>(null);
  readonly runs = signal<PredictionRun[]>([]);
  readonly loading = signal(false);
  readonly failed = signal(false);

  horizonDays = 7;
  lookbackDays = 30;
  airlineCode = '';
  airportCode = '';

  readonly trafficColumns = computed<CategoryCount[]>(() =>
    (this.traffic()?.daily ?? []).map((p) => ({ label: p.label.slice(5), count: p.value })),
  );

  readonly delayColumns = computed<CategoryCount[]>(() =>
    (this.delayRisk()?.byTimeSlot ?? []).map((p) => ({ label: p.label, count: p.value })),
  );

  ngOnInit(): void {
    this.loadRuns();
  }

  private request(): ForecastRequest {
    return {
      horizonDays: this.horizonDays,
      lookbackDays: this.lookbackDays,
      airlineCode: this.airlineCode || null,
      airportCode: this.airportCode || null,
    };
  }

  generate(): void {
    this.loading.set(true);
    this.failed.set(false);
    const req = this.request();
    this.api.traffic(req).subscribe({
      next: (t) => {
        this.traffic.set(t);
        this.api.delayRisk(req).subscribe({
          next: (d) => {
            this.delayRisk.set(d);
            this.loading.set(false);
            this.loadRuns();
          },
          error: () => this.fail(),
        });
      },
      error: () => this.fail(),
    });
  }

  riskClass(level: string | undefined): string {
    switch (level) {
      case 'ÉLEVÉ':
        return 'risk-high';
      case 'MODÉRÉ':
        return 'risk-med';
      default:
        return 'risk-low';
    }
  }

  private loadRuns(): void {
    this.api.runs(15).subscribe({ next: (r) => this.runs.set(r) });
  }

  private fail(): void {
    this.loading.set(false);
    this.failed.set(true);
  }
}
