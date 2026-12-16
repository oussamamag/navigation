import { KeyValuePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { AuthService } from '../../../core/services/auth.service';
import { PageHeaderComponent } from '../../../shared/page-header/page-header.component';
import { FLIGHT_STATUSES } from '../../flights/flights.models';
import { ExportFilters, ImportReport, LdapStatus } from './integrations.models';
import { IntegrationsService } from './integrations.service';

/**
 * Admin → Intégrations (Phase 3E + cahier des charges §9.5). Three panels, each shown only when
 * the user holds the matching permission (cosmetic; the backend @PreAuthorize is the real gate):
 *  - Import flights (FLIGHTS:CREATE): paste/upload JSON or CSV, or load an Excel .xlsx workbook
 *    → structured import report (same validation/row-report shape for all three formats).
 *  - Export flights (FLIGHTS:EXPORT): multi-criteria filters → download JSON, CSV or Excel.
 *  - LDAP/AD status (ADMIN): read-only config summary — never shows any secret.
 */
@Component({
  selector: 'app-integrations',
  standalone: true,
  imports: [
    KeyValuePipe,
    FormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatButtonModule,
    MatButtonToggleModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatProgressBarModule,
    MatSnackBarModule,
    MatTooltipModule,
  ],
  templateUrl: './integrations.component.html',
  styleUrl: './integrations.component.scss',
})
export class IntegrationsComponent implements OnInit {
  private readonly api = inject(IntegrationsService);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly statuses = FLIGHT_STATUSES;

  readonly canImport = this.auth.hasPermission('FLIGHTS:CREATE');
  readonly canExport = this.auth.hasPermission('FLIGHTS:EXPORT');
  readonly isAdmin = this.auth.hasPermission('ADMIN:READ');

  // --- Import state ---
  importFormat: 'JSON' | 'CSV' | 'EXCEL' = 'JSON';
  importText = '';
  /** Only populated for EXCEL — the workbook is binary, never read as text (would corrupt it). */
  importFile: File | null = null;
  readonly importing = signal(false);
  readonly report = signal<ImportReport | null>(null);

  // --- Export state ---
  filters: ExportFilters = {};

  // --- LDAP state ---
  readonly ldap = signal<LdapStatus | null>(null);
  readonly ldapLoading = signal(false);
  readonly ldapError = signal(false);

  ngOnInit(): void {
    if (this.isAdmin) {
      this.loadLdap();
    }
  }

  // --- Import ---

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }
    if (file.name.toLowerCase().endsWith('.xlsx')) {
      // Binary workbook — kept as a File/Blob, never decoded as text (that would corrupt it).
      this.importFile = file;
      this.importText = '';
      this.importFormat = 'EXCEL';
    } else {
      this.importFile = null;
      file.text().then((text) => {
        this.importText = text;
        this.importFormat = file.name.toLowerCase().endsWith('.csv') ? 'CSV' : 'JSON';
      });
    }
    input.value = '';
  }

  runImport(): void {
    if (this.importFormat === 'EXCEL') {
      if (!this.importFile) {
        this.snack.open('Chargez un fichier .xlsx à importer.', 'OK', { duration: 3000 });
        return;
      }
      this.importing.set(true);
      this.report.set(null);
      this.api.importXlsx(this.importFile).subscribe({
        next: (r) => this.onImportSuccess(r),
        error: (e) => this.onImportError(e),
      });
      return;
    }

    const payload = this.importText.trim();
    if (!payload) {
      this.snack.open('Collez ou chargez des données à importer.', 'OK', { duration: 3000 });
      return;
    }
    this.importing.set(true);
    this.report.set(null);
    const call =
      this.importFormat === 'CSV' ? this.api.importCsv(payload) : this.safeJson(payload);
    if (!call) {
      this.importing.set(false);
      return;
    }
    call.subscribe({
      next: (r) => this.onImportSuccess(r),
      error: (e) => this.onImportError(e),
    });
  }

  private onImportSuccess(r: ImportReport): void {
    this.report.set(r);
    this.importing.set(false);
    this.snack.open(
      `Import terminé : ${r.imported} créé(s), ${r.updated} mis à jour, ${r.failed} échec(s).`,
      'OK',
      { duration: 4000 },
    );
  }

  private onImportError(e: { error?: { detail?: string } }): void {
    this.importing.set(false);
    this.snack.open(e?.error?.detail ?? "Échec de l'import", 'Fermer', { duration: 5000 });
  }

  private safeJson(payload: string) {
    try {
      return this.api.importJson(payload);
    } catch {
      this.snack.open('JSON invalide.', 'Fermer', { duration: 4000 });
      return null;
    }
  }

  // --- Export ---

  exportJson(): void {
    this.api.exportJson(this.filters);
  }

  exportCsv(): void {
    this.api.exportCsv(this.filters);
  }

  exportXlsx(): void {
    this.api.exportXlsx(this.filters);
  }

  // --- LDAP ---

  loadLdap(): void {
    this.ldapLoading.set(true);
    this.ldapError.set(false);
    this.api.ldapStatus().subscribe({
      next: (s) => {
        this.ldap.set(s);
        this.ldapLoading.set(false);
      },
      error: () => {
        this.ldapError.set(true);
        this.ldapLoading.set(false);
      },
    });
  }

  outcomeClass(outcome: string): string {
    return outcome.toLowerCase();
  }

  get mappingCount(): number {
    return Object.keys(this.ldap()?.groupRoleMappings ?? {}).length;
  }
}
