import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { SystemService } from '../../core/services/system.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { Site } from '../multi-site/multi-site.models';
import { SitesService } from '../multi-site/sites.service';
import { ColumnChartComponent } from '../statistics/column-chart.component';
import { BarItem, HBarsComponent } from '../statistics/h-bars.component';
import { StatisticsOverview } from '../statistics/statistics.models';
import { StatisticsService } from '../statistics/statistics.service';
import { DashboardSummary, NotificationItem, RangePreset } from './dashboard.models';
import { DashboardService } from './dashboard.service';

/** Trend vs. the immediately preceding period of equal length. Omitted (no previous-period
 * comparison exists) for the `all` range and for tiles that aren't traffic-derived — the other
 * KPIs are live snapshot counts, not windowed, so "vs previous period" isn't meaningful for them. */
interface KpiTrend {
  direction: 'up' | 'down' | 'flat';
  text: string;
}

/** A single KPI tile. `route` is null when the metric is unavailable (no permission) — then the
 * tile shows an em-dash and is not clickable. */
interface KpiTile {
  label: string;
  value: string;
  icon: string;
  hint: string;
  accent: string;
  route: string | null;
  trend?: KpiTrend;
}

type BackendState =
  | { kind: 'loading' }
  | { kind: 'ok'; service: string; time: string }
  | { kind: 'error' };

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

const RANGE_LABELS: Record<RangePreset, string> = {
  '7d': '7 j',
  '30d': '30 j',
  '90d': '90 j',
  ytd: 'Année',
  all: 'Tout',
};

/** Accent per alert severity, matching the palette already used for statuses/tiles. */
const ALERT_SEVERITY_ACCENT: Record<string, string> = {
  INFO: '#2f6fed',
  WARNING: '#e08a1e',
  CRITICAL: '#c53b3b',
};

/** Accent per certification {@code ExpiryStatus}, matching the "Certifications" tile family. */
const CERT_STATUS_ACCENT: Record<string, string> = {
  EXPIRED: '#c53b3b',
  EXPIRING_SOON: '#906211',
  VALID: '#1c7a43',
  NONE: '#8a97ab',
};

/**
 * Consolidated command dashboard (Phase 4.2 / SPEC §7 page-1). One server call feeds every tile and
 * chart. Traffic is always global ("toutes stations" — flights are not site-attributable); the
 * workforce KPIs can be scoped to a site. Each cross-module KPI is gated server-side, so a tile whose
 * payload field is null renders an em-dash and is non-clickable — same UX as before, now enforced.
 */
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [
    DatePipe,
    RouterLink,
    FormsModule,
    PageHeaderComponent,
    ColumnChartComponent,
    HBarsComponent,
    MatCardModule,
    MatIconModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatSelectModule,
    MatFormFieldModule,
    MatProgressBarModule,
    MatProgressSpinnerModule,
  ],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
})
export class DashboardComponent implements OnInit {
  private readonly system = inject(SystemService);
  private readonly auth = inject(AuthService);
  private readonly api = inject(DashboardService);
  private readonly sitesApi = inject(SitesService);
  private readonly statisticsApi = inject(StatisticsService);

  readonly username = this.auth.user()?.username ?? '';
  readonly canViewSites = this.auth.hasPermission('SITES:READ');
  readonly ranges: RangePreset[] = ['7d', '30d', '90d', 'ytd', 'all'];
  readonly rangeLabels = RANGE_LABELS;

  /** Placeholder counts for the skeleton grid — shaped like the real KPI tiles / chart row. */
  readonly skeletonTiles = Array.from({ length: 7 });
  readonly skeletonCharts = Array.from({ length: 3 });

  readonly backend = signal<BackendState>({ kind: 'loading' });
  readonly summary = signal<DashboardSummary | null>(null);
  readonly loading = signal(true);
  readonly error = signal(false);
  readonly sites = signal<Site[]>([]);

  /** Traffic overview for the period immediately preceding the selected range — feeds tile trend
   * arrows. Null for the `all` range (no previous period) or while unavailable. */
  readonly previousTraffic = signal<StatisticsOverview | null>(null);

  readonly selectedRange = signal<RangePreset>('30d');
  readonly selectedSiteId = signal<string>('');

  /** True only on the very first load (nothing to show yet) — drives the skeleton placeholders.
   * A range/site change afterwards keeps showing the stale summary with a top progress bar instead
   * of blanking the screen. */
  readonly firstLoad = computed(() => this.loading() && !this.summary() && !this.error());

  readonly tiles = computed<KpiTile[]>(() =>
    this.buildTiles(this.summary(), this.previousTraffic()),
  );

  readonly statusBars = computed<BarItem[]>(() =>
    (this.summary()?.traffic.byStatus ?? []).map((c) => ({
      label: c.label,
      count: c.count,
      color: STATUS_COLOR[c.label] ?? 'var(--navigation-primary)',
    })),
  );

  readonly notifications = computed<NotificationItem[]>(() => this.summary()?.notifications ?? []);

  ngOnInit(): void {
    this.system.ping().subscribe({
      next: (p) => this.backend.set({ kind: 'ok', service: p.service, time: p.time }),
      error: () => this.backend.set({ kind: 'error' }),
    });

    if (this.canViewSites) {
      this.sitesApi.list().subscribe({
        next: (list) => this.sites.set(list),
        error: () => {
          /* selector simply stays empty — dashboard remains global */
        },
      });
    }

    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.error.set(false);
    const { from, to } = this.window(this.selectedRange());
    this.api.summary(this.selectedSiteId() || null, from, to).subscribe({
      next: (s) => {
        this.summary.set(s);
        this.loading.set(false);
      },
      error: () => {
        this.error.set(true);
        this.loading.set(false);
      },
    });

    this.previousTraffic.set(null);
    const previous = this.previousWindow(this.selectedRange());
    if (previous) {
      this.statisticsApi.overview(previous.from, previous.to).subscribe({
        next: (o) => this.previousTraffic.set(o),
        error: () => {
          /* trend arrows simply stay hidden — not worth surfacing as a dashboard error */
        },
      });
    }
  }

  onRangeChange(range: RangePreset): void {
    this.selectedRange.set(range);
    this.load();
  }

  onSiteChange(siteId: string): void {
    this.selectedSiteId.set(siteId);
    this.load();
  }

  /** Template helper to narrow the union inside the 'ok' case. */
  asOk(s: BackendState): Extract<BackendState, { kind: 'ok' }> {
    return s as Extract<BackendState, { kind: 'ok' }>;
  }

  /** Icon for a notification row: alert bell for alerts, expiry-flavoured for certifications. */
  notificationIcon(n: NotificationItem): string {
    if (n.kind === 'ALERT') {
      return 'notifications_active';
    }
    return n.severity === 'EXPIRED' ? 'event_busy' : 'verified';
  }

  /** Accent color for a notification row, keyed off its severity/status. */
  notificationAccent(n: NotificationItem): string {
    return n.kind === 'ALERT'
      ? (ALERT_SEVERITY_ACCENT[n.severity] ?? 'var(--navigation-primary)')
      : (CERT_STATUS_ACCENT[n.severity] ?? 'var(--navigation-primary)');
  }

  /** Resolve a preset to an ISO window; `all` is unbounded (both null). */
  private window(range: RangePreset): { from: string | null; to: string | null } {
    if (range === 'all') {
      return { from: null, to: null };
    }
    const now = new Date();
    const from = new Date(now);
    if (range === 'ytd') {
      from.setMonth(0, 1);
      from.setHours(0, 0, 0, 0);
    } else {
      const days = range === '7d' ? 7 : range === '90d' ? 90 : 30;
      from.setDate(from.getDate() - days);
    }
    return { from: from.toISOString(), to: now.toISOString() };
  }

  /** The equal-length window immediately preceding the selected range, for trend arrows. Only
   * defined for the fixed-length presets (7d/30d/90d) — `ytd` and `all` have no clean "previous
   * period" of the same shape. */
  private previousWindow(range: RangePreset): { from: string; to: string } | null {
    if (range !== '7d' && range !== '30d' && range !== '90d') {
      return null;
    }
    const days = range === '7d' ? 7 : range === '90d' ? 90 : 30;
    const to = new Date();
    to.setDate(to.getDate() - days);
    const from = new Date(to);
    from.setDate(from.getDate() - days);
    return { from: from.toISOString(), to: to.toISOString() };
  }

  /** Trend arrow for a count (relative % change vs the previous period), or undefined if there's
   * no previous-period figure to compare against (a "vs 0" comparison isn't a real trend). */
  private trendPct(current: number, previous: number | null | undefined): KpiTrend | undefined {
    if (previous === null || previous === undefined || previous === 0) {
      return undefined;
    }
    const deltaPct = Math.round(((current - previous) / previous) * 1000) / 10;
    return this.trendFrom(deltaPct, (d) => `${d > 0 ? '+' : ''}${d}% vs période préc.`);
  }

  /** Trend arrow for a rate already expressed in percent (e.g. ponctualité) — compares by
   * percentage POINTS, not a relative percent-of-percent, which is the standard way to express a
   * rate's movement. */
  private trendPoints(current: number, previous: number | null | undefined): KpiTrend | undefined {
    if (previous === null || previous === undefined) {
      return undefined;
    }
    const deltaPts = Math.round((current - previous) * 10) / 10;
    return this.trendFrom(deltaPts, (d) => `${d > 0 ? '+' : ''}${d} pt vs période préc.`);
  }

  private trendFrom(delta: number, format: (d: number) => string): KpiTrend {
    if (delta === 0) {
      return { direction: 'flat', text: '= vs période préc.' };
    }
    return { direction: delta > 0 ? 'up' : 'down', text: format(delta) };
  }

  private buildTiles(s: DashboardSummary | null, previous: StatisticsOverview | null): KpiTile[] {
    const num = (v: number | null | undefined): string =>
      v === null || v === undefined ? '—' : `${v}`;
    const t = s?.traffic;
    const prevOnTimeRatePct = previous
      ? Math.round(
          (Math.max(0, previous.totalFlights - previous.delayed - previous.cancelled) * 1000) /
            Math.max(1, previous.totalFlights),
        ) / 10
      : null;
    return [
      {
        label: 'Vols enregistrés',
        value: num(t?.totalFlights),
        icon: 'flight',
        hint: 'Exploitation · toutes stations',
        accent: '#2f6fed',
        route: t ? '/flights' : null,
        trend: t ? this.trendPct(t.totalFlights, previous?.totalFlights) : undefined,
      },
      {
        label: 'Ponctualité',
        value: t ? `${t.onTimeRatePct}%` : '—',
        icon: 'schedule',
        hint: t ? `${t.onTime} vols à l'heure` : 'À l’heure',
        accent: '#1c7a43',
        route: t ? '/flights' : null,
        trend: t ? this.trendPoints(t.onTimeRatePct, prevOnTimeRatePct) : undefined,
      },
      {
        label: 'Agents',
        value: num(s?.agentsCount),
        icon: 'groups',
        hint: s?.workforceSiteScoped && s.site ? `Station ${s.site.code}` : 'Effectif global',
        accent: '#6b46d6',
        route: s?.agentsCount !== null && s?.agentsCount !== undefined ? '/agents' : null,
      },
      {
        label: 'Certifications à échéance',
        value: num(s?.certificationsExpiringSoon),
        icon: 'verified',
        hint: s && s.expiryWindowDays > 0 ? `≤ ${s.expiryWindowDays} jours` : 'Échéances proches',
        accent: '#906211',
        route:
          s?.certificationsExpiringSoon !== null && s?.certificationsExpiringSoon !== undefined
            ? '/certifications'
            : null,
      },
      {
        label: 'Documents',
        value: num(s?.documentsCount),
        icon: 'description',
        hint: 'AIS · GED',
        accent: '#7b61ff',
        route: s?.documentsCount !== null && s?.documentsCount !== undefined ? '/ais' : null,
      },
      {
        label: 'Alertes ouvertes',
        value: num(s?.openAlerts),
        icon: 'notifications_active',
        hint: 'Centre d’alertes',
        accent: '#c53b3b',
        route: s?.openAlerts !== null && s?.openAlerts !== undefined ? '/alerts' : null,
      },
      {
        label: 'Anomalies ouvertes',
        value: num(s?.openAnomalies),
        icon: 'report',
        hint: 'Revue humaine requise',
        accent: '#b26a00',
        route: s?.openAnomalies !== null && s?.openAnomalies !== undefined ? '/anomalies' : null,
      },
    ];
  }
}
