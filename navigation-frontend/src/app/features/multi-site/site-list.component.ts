import { AfterViewInit, Component, OnInit, ViewChild, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { AuthService } from '../../core/services/auth.service';
import {
  ConfirmData,
  ConfirmDialogComponent,
} from '../../shared/confirm-dialog/confirm-dialog.component';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { Site } from './multi-site.models';
import { SiteFormData, SiteFormDialogComponent } from './site-form-dialog.component';
import { SitesService } from './sites.service';

/** Admin CRUD for sites (SITES:CREATE/UPDATE/DELETE). Reuses the agents/users list pattern. */
@Component({
  selector: 'app-site-list',
  standalone: true,
  imports: [
    PageHeaderComponent,
    MatCardModule,
    MatTableModule,
    MatSortModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatMenuModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './site-list.component.html',
  styleUrl: './site-list.component.scss',
})
export class SiteListComponent implements OnInit, AfterViewInit {
  private readonly api = inject(SitesService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly dataSource = new MatTableDataSource<Site>([]);
  readonly loading = signal(true);
  readonly total = signal(0);
  readonly columns = ['code', 'name', 'location', 'timezone', 'services', 'status', 'actions'];

  readonly canCreate = this.auth.hasPermission('SITES:CREATE');
  readonly canUpdate = this.auth.hasPermission('SITES:UPDATE');
  readonly canDelete = this.auth.hasPermission('SITES:DELETE');

  @ViewChild(MatSort) sort!: MatSort;
  @ViewChild(MatPaginator) paginator!: MatPaginator;

  ngOnInit(): void {
    this.reload();
  }

  ngAfterViewInit(): void {
    this.dataSource.sort = this.sort;
    this.dataSource.paginator = this.paginator;
    this.dataSource.filterPredicate = (s, filter) =>
      `${s.code} ${s.name} ${s.icaoCode ?? ''} ${s.city ?? ''} ${s.country ?? ''}`
        .toLowerCase()
        .includes(filter);
    this.dataSource.sortingDataAccessor = (s, prop) => {
      if (prop === 'status') return String(s.active);
      if (prop === 'location') return `${s.city ?? ''} ${s.country ?? ''}`.toLowerCase();
      if (prop === 'services') return s.servicesCount;
      return String((s as unknown as Record<string, unknown>)[prop] ?? '').toLowerCase();
    };
  }

  reload(): void {
    this.loading.set(true);
    this.api.list().subscribe({
      next: (rows) => {
        this.dataSource.data = rows;
        this.total.set(rows.length);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  applyFilter(value: string): void {
    this.dataSource.filter = value.trim().toLowerCase();
  }

  create(): void {
    const data: SiteFormData = { mode: 'create' };
    this.dialog.open(SiteFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.create(payload).subscribe({
          next: () => this.done('Site créé'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  edit(site: Site): void {
    const data: SiteFormData = { mode: 'edit', site };
    this.dialog.open(SiteFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.update(site.id, payload).subscribe({
          next: () => this.done('Site mis à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  remove(site: Site): void {
    const confirm: ConfirmData = {
      title: 'Supprimer le site',
      message:
        site.servicesCount > 0
          ? `« ${site.name} » a ${site.servicesCount} service(s) rattaché(s). Réaffectez-les avant de supprimer.`
          : `Supprimer définitivement « ${site.name} » ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.delete(site.id).subscribe({
          next: () => this.done('Site supprimé'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  private done(message: string): void {
    this.snack.open(message, 'OK', { duration: 3000 });
    this.reload();
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
