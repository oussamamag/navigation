import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { SupervisionReport } from './multi-site.models';
import { SitesService } from './sites.service';

interface StatTile {
  label: string;
  value: string;
  icon: string;
  hint: string;
  accent: string;
}

type State =
  | { kind: 'loading' }
  | { kind: 'ok'; report: SupervisionReport }
  | { kind: 'empty' }
  | { kind: 'error' };

/**
 * Multi-site supervision (Phase 4.1). A KPI header + a per-site roll-up table (services, agents,
 * active staff, certifications approaching expiry) with a totals footer. Read-only: the data comes
 * from the RBAC-guarded /sites/supervision endpoint (SITES:READ).
 */
@Component({
  selector: 'app-supervision',
  standalone: true,
  imports: [
    DatePipe,
    PageHeaderComponent,
    RouterLink,
    MatCardModule,
    MatIconModule,
    MatTableModule,
    MatButtonModule,
    MatTooltipModule,
    MatProgressBarModule,
  ],
  templateUrl: './supervision.component.html',
  styleUrl: './supervision.component.scss',
})
export class SupervisionComponent implements OnInit {
  private readonly api = inject(SitesService);
  private readonly auth = inject(AuthService);

  readonly state = signal<State>({ kind: 'loading' });
  readonly canManage = this.auth.hasPermission('SITES:CREATE');
  readonly columns = ['site', 'status', 'services', 'agents', 'staffActive', 'expiring'];

  readonly tiles = computed<StatTile[]>(() => {
    const s = this.state();
    if (s.kind !== 'ok') {
      return this.blankTiles();
    }
    const t = s.report.totals;
    const activeSites = s.report.rows.filter((r) => r.siteId && r.active).length;
    return [
      { label: 'Sites actifs', value: `${activeSites}`, icon: 'hub', hint: 'Supervision multi-site', accent: '#2f6fed' },
      { label: 'Services', value: `${t.servicesCount}`, icon: 'account_tree', hint: 'Unités rattachées', accent: '#7b61ff' },
      { label: 'Agents actifs', value: `${t.staffActive}`, icon: 'groups', hint: `sur ${t.agentsCount} au total`, accent: '#1f8a4c' },
      { label: 'Certifs à échéance', value: `${t.certificationsExpiringSoon}`, icon: 'verified', hint: `≤ ${s.report.expiryWindowDays} jours`, accent: '#e08a1e' },
    ];
  });

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.state.set({ kind: 'loading' });
    this.api.supervision().subscribe({
      next: (report) =>
        this.state.set(report.rows.length === 0 ? { kind: 'empty' } : { kind: 'ok', report }),
      error: () => this.state.set({ kind: 'error' }),
    });
  }

  /** Narrow the union for the template's 'ok' branch. */
  asOk(s: State): Extract<State, { kind: 'ok' }> {
    return s as Extract<State, { kind: 'ok' }>;
  }

  private blankTiles(): StatTile[] {
    return [
      { label: 'Sites actifs', value: '—', icon: 'hub', hint: 'Supervision multi-site', accent: '#2f6fed' },
      { label: 'Services', value: '—', icon: 'account_tree', hint: 'Unités rattachées', accent: '#7b61ff' },
      { label: 'Agents actifs', value: '—', icon: 'groups', hint: 'Effectif', accent: '#1f8a4c' },
      { label: 'Certifs à échéance', value: '—', icon: 'verified', hint: 'Échéances', accent: '#e08a1e' },
    ];
  }
}
