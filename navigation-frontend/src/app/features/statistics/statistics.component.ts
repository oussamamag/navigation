import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { AuthService } from '../../core/services/auth.service';
import { AiService } from '../ai-assistant/ai.service';
import { StatsInsightResponse } from '../ai-assistant/ai.models';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { BarItem, HBarsComponent } from './h-bars.component';
import { ColumnChartComponent } from './column-chart.component';
import { StatisticsOverview } from './statistics.models';
import { StatisticsService } from './statistics.service';

const STATUS_COLOR: Record<string, string> = {
  SCHEDULED: '#8a97ab',
  BOARDING: '#2f6fed',
  DEPARTED: '#6b46d6',
  EN_ROUTE: '#6b46d6',
  LANDED: '#1f8a4c',
  DELAYED: '#e08a1e',
  CANCELLED: '#c53b3b',
  DIVERTED: '#c53b3b',
};

@Component({
  selector: 'app-statistics',
  standalone: true,
  imports: [
    FormsModule,
    PageHeaderComponent,
    HBarsComponent,
    ColumnChartComponent,
    MatCardModule,
    MatButtonModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './statistics.component.html',
  styleUrl: './statistics.component.scss',
})
export class StatisticsComponent implements OnInit {
  private readonly api = inject(StatisticsService);
  private readonly ai = inject(AiService);
  private readonly auth = inject(AuthService);

  readonly data = signal<StatisticsOverview | null>(null);
  readonly loading = signal(true);
  readonly canExport = this.auth.hasPermission('STATISTICS:EXPORT');

  /** SPEC §8.8 "aide à l'analyse statistique" — narrative read of the figures above, grounded
   * strictly in them (never invented). */
  readonly insight = signal<StatsInsightResponse | null>(null);
  readonly analyzing = signal(false);
  readonly analysisError = signal<string | null>(null);

  from = '';
  to = '';

  readonly statusBars = computed<BarItem[]>(() =>
    (this.data()?.byStatus ?? []).map((c) => ({
      label: c.label,
      count: c.count,
      color: STATUS_COLOR[c.label] ?? 'var(--navigation-primary)',
    })),
  );

  ngOnInit(): void {
    this.load();
  }

  /** SPEC §8.4 "statistiques journalières/hebdo/mensuelles/annuelles" — quick date-range presets. */
  applyPreset(preset: 'day' | 'week' | 'month' | 'year'): void {
    const now = new Date();
    const start = new Date(now);
    switch (preset) {
      case 'day':
        break;
      case 'week':
        start.setDate(now.getDate() - now.getDay());
        break;
      case 'month':
        start.setDate(1);
        break;
      case 'year':
        start.setMonth(0, 1);
        break;
    }
    this.from = start.toISOString().slice(0, 10);
    this.to = now.toISOString().slice(0, 10);
    this.load();
  }

  load(): void {
    this.loading.set(true);
    // The range changed — the previous narrative no longer describes what's on screen.
    this.insight.set(null);
    this.analysisError.set(null);
    this.api.overview(this.from || null, this.to || null).subscribe({
      next: (d) => {
        this.data.set(d);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  analyze(): void {
    this.analyzing.set(true);
    this.analysisError.set(null);
    this.insight.set(null);
    // Réponse progressive : la carte apparaît au premier mot et le texte grandit au fil de l'écriture.
    let pending: StatsInsightResponse | null = null;
    this.ai.statisticsInsightStream(this.from || null, this.to || null).subscribe({
      next: (e) => {
        switch (e.type) {
          case 'meta':
            pending = {
              conversationId: '',
              from: this.from || null,
              to: this.to || null,
              insight: '',
              provider: e.provider,
              model: e.model,
            };
            break;
          case 'token':
            if (this.analyzing()) {
              this.analyzing.set(false);
              this.insight.set(pending);
            }
            this.insight.update((i) => (i ? { ...i, insight: i.insight + e.text } : i));
            break;
          case 'done':
            this.analyzing.set(false);
            this.insight.update((i) =>
              i ? { ...i, conversationId: e.conversationId, unverified: e.unverified ?? [] } : i,
            );
            break;
          case 'error':
            this.analyzing.set(false);
            this.analysisError.set(e.message);
            break;
        }
      },
      error: (e) => {
        this.analyzing.set(false);
        this.analysisError.set(e?.error?.detail ?? "Analyse impossible pour l'instant.");
      },
      complete: () => this.analyzing.set(false),
    });
  }

  exportCsv(): void {
    this.api.exportCsv(this.from || null, this.to || null);
  }

  exportPdf(): void {
    this.api.exportPdf(this.from || null, this.to || null);
  }

  exportExcel(): void {
    this.api.exportExcel(this.from || null, this.to || null);
  }
}
