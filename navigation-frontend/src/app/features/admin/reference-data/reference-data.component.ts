import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTooltipModule } from '@angular/material/tooltip';
import { AuthService } from '../../../core/services/auth.service';
import {
  ConfirmDialogComponent,
  ConfirmData,
} from '../../../shared/confirm-dialog/confirm-dialog.component';
import { PageHeaderComponent } from '../../../shared/page-header/page-header.component';
import { CategoryFormDialogComponent, CategoryFormData } from './category-form-dialog.component';
import { CategoryEntry, CertificationTypeEntry } from './reference-data.models';
import { ReferenceDataService } from './reference-data.service';

/**
 * Administration — reference-data / categories (SPEC §3.11/§9.3 "paramétrage des
 * référentiels/catégories" + "gestion des types documentaires"). Two tabs: documentary
 * categories and certification types — both simple (code, name) lookups that used to be fixed in
 * a Liquibase seed with no UI to add/edit/deactivate entries.
 */
@Component({
  selector: 'app-reference-data',
  standalone: true,
  imports: [
    PageHeaderComponent,
    MatCardModule,
    MatTabsModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './reference-data.component.html',
  styleUrl: './reference-data.component.scss',
})
export class ReferenceDataComponent implements OnInit {
  private readonly api = inject(ReferenceDataService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly canCreate = this.auth.hasPermission('ADMIN:CREATE');
  readonly canUpdate = this.auth.hasPermission('ADMIN:UPDATE');

  readonly categories = signal<CategoryEntry[]>([]);
  readonly certTypes = signal<CertificationTypeEntry[]>([]);
  readonly loadingCategories = signal(true);
  readonly loadingCertTypes = signal(true);

  readonly categoryColumns = ['code', 'name', 'status', 'actions'];
  readonly certTypeColumns = ['code', 'name', 'validityMonths', 'status', 'actions'];

  ngOnInit(): void {
    this.reloadCategories();
    this.reloadCertTypes();
  }

  reloadCategories(): void {
    this.loadingCategories.set(true);
    this.api.listDocumentCategories().subscribe({
      next: (c) => {
        this.categories.set(c);
        this.loadingCategories.set(false);
      },
      error: () => this.loadingCategories.set(false),
    });
  }

  reloadCertTypes(): void {
    this.loadingCertTypes.set(true);
    this.api.listCertificationTypes().subscribe({
      next: (t) => {
        this.certTypes.set(t);
        this.loadingCertTypes.set(false);
      },
      error: () => this.loadingCertTypes.set(false),
    });
  }

  // --- document categories --------------------------------------------------------------------

  createCategory(): void {
    const data: CategoryFormData = { mode: 'create', kind: 'document-category' };
    this.dialog.open(CategoryFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.createDocumentCategory(payload).subscribe({
          next: () => this.done('Catégorie créée', () => this.reloadCategories()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  editCategory(entry: CategoryEntry): void {
    const data: CategoryFormData = { mode: 'edit', kind: 'document-category', entry };
    this.dialog.open(CategoryFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.updateDocumentCategory(entry.id, payload).subscribe({
          next: () => this.done('Catégorie mise à jour', () => this.reloadCategories()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  toggleCategoryActive(entry: CategoryEntry): void {
    const activating = !entry.active;
    const confirm: ConfirmData = {
      title: activating ? 'Réactiver la catégorie' : 'Désactiver la catégorie',
      message: `${activating ? 'Réactiver' : 'Désactiver'} la catégorie « ${entry.name} » ? `
        + (activating ? '' : 'Les documents existants conservent cette catégorie ; elle disparaît seulement des listes de création.'),
      confirmLabel: activating ? 'Réactiver' : 'Désactiver',
      danger: !activating,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        const req = activating
          ? this.api.reactivateDocumentCategory(entry.id)
          : this.api.deactivateDocumentCategory(entry.id);
        req.subscribe({
          next: () => this.done(activating ? 'Catégorie réactivée' : 'Catégorie désactivée', () => this.reloadCategories()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  // --- certification types ----------------------------------------------------------------------

  createCertType(): void {
    const data: CategoryFormData = { mode: 'create', kind: 'certification-type' };
    this.dialog.open(CategoryFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.createCertificationType(payload).subscribe({
          next: () => this.done('Type de certification créé', () => this.reloadCertTypes()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  editCertType(entry: CertificationTypeEntry): void {
    const data: CategoryFormData = { mode: 'edit', kind: 'certification-type', entry };
    this.dialog.open(CategoryFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.updateCertificationType(entry.id, payload).subscribe({
          next: () => this.done('Type de certification mis à jour', () => this.reloadCertTypes()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  toggleCertTypeActive(entry: CertificationTypeEntry): void {
    const activating = !entry.active;
    const confirm: ConfirmData = {
      title: activating ? 'Réactiver le type' : 'Désactiver le type',
      message: `${activating ? 'Réactiver' : 'Désactiver'} le type de certification « ${entry.name} » ? `
        + (activating ? '' : 'Les certifications existantes conservent ce type ; il disparaît seulement des listes de création.'),
      confirmLabel: activating ? 'Réactiver' : 'Désactiver',
      danger: !activating,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        const req = activating
          ? this.api.reactivateCertificationType(entry.id)
          : this.api.deactivateCertificationType(entry.id);
        req.subscribe({
          next: () => this.done(activating ? 'Type réactivé' : 'Type désactivé', () => this.reloadCertTypes()),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  private done(message: string, reload: () => void): void {
    this.snack.open(message, 'OK', { duration: 3000 });
    reload();
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
