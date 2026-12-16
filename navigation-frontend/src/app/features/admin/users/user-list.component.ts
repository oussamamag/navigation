import { AfterViewInit, Component, OnInit, ViewChild, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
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
import { AuthService } from '../../../core/services/auth.service';
import {
  ConfirmDialogComponent,
  ConfirmData,
} from '../../../shared/confirm-dialog/confirm-dialog.component';
import { PageHeaderComponent } from '../../../shared/page-header/page-header.component';
import { AdminUser, RoleInfo } from './user-admin.models';
import { UserAdminService } from './user-admin.service';
import { ResetPasswordDialogComponent } from './reset-password-dialog.component';
import { UserFormDialogComponent, UserFormData } from './user-form-dialog.component';

@Component({
  selector: 'app-user-list',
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
    MatChipsModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './user-list.component.html',
  styleUrl: './user-list.component.scss',
})
export class UserListComponent implements OnInit, AfterViewInit {
  private readonly api = inject(UserAdminService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly dataSource = new MatTableDataSource<AdminUser>([]);
  readonly roles = signal<RoleInfo[]>([]);
  readonly loading = signal(true);
  readonly total = signal(0);
  readonly columns = ['username', 'email', 'roles', 'status', 'actions'];

  readonly canCreate = this.auth.hasPermission('USERS:CREATE');
  readonly canUpdate = this.auth.hasPermission('USERS:UPDATE');
  readonly canDelete = this.auth.hasPermission('USERS:DELETE');
  readonly currentUsername = this.auth.user()?.username ?? '';

  @ViewChild(MatSort) sort!: MatSort;
  @ViewChild(MatPaginator) paginator!: MatPaginator;

  ngOnInit(): void {
    this.api.listRoles().subscribe({ next: (r) => this.roles.set(r) });
    this.reload();
  }

  ngAfterViewInit(): void {
    this.dataSource.sort = this.sort;
    this.dataSource.paginator = this.paginator;
    this.dataSource.filterPredicate = (u, filter) =>
      `${u.username} ${u.email} ${u.roles.join(' ')}`.toLowerCase().includes(filter);
    this.dataSource.sortingDataAccessor = (u, prop) =>
      prop === 'status' ? String(u.enabled) : String((u as unknown as Record<string, unknown>)[prop]);
  }

  reload(): void {
    this.loading.set(true);
    this.api.listUsers().subscribe({
      next: (u) => {
        this.dataSource.data = u;
        this.total.set(u.length);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  applyFilter(value: string): void {
    this.dataSource.filter = value.trim().toLowerCase();
  }

  initials(username: string): string {
    return username.slice(0, 2).toUpperCase();
  }

  create(): void {
    const data: UserFormData = { mode: 'create', roles: this.roles() };
    this.dialog.open(UserFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.create(payload).subscribe({
          next: () => this.done('Utilisateur créé'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  edit(user: AdminUser): void {
    const data: UserFormData = { mode: 'edit', roles: this.roles(), user };
    this.dialog.open(UserFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.update(user.id, payload).subscribe({
          next: () => this.done('Utilisateur mis à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  toggleStatus(user: AdminUser): void {
    const enabling = !user.enabled;
    const confirm: ConfirmData = {
      title: enabling ? 'Activer le compte' : 'Désactiver le compte',
      message: `${enabling ? 'Activer' : 'Désactiver'} l’utilisateur « ${user.username} » ?`,
      confirmLabel: enabling ? 'Activer' : 'Désactiver',
      danger: !enabling,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.setStatus(user.id, enabling).subscribe({
          next: () => this.done(enabling ? 'Compte activé' : 'Compte désactivé'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  resetPassword(user: AdminUser): void {
    this.dialog
      .open(ResetPasswordDialogComponent, { data: { username: user.username } })
      .afterClosed()
      .subscribe((pw: string | undefined) => {
        if (pw) {
          this.api.resetPassword(user.id, pw).subscribe({
            next: () => this.done('Mot de passe réinitialisé'),
            error: (e) => this.fail(e),
          });
        }
      });
  }

  remove(user: AdminUser): void {
    const confirm: ConfirmData = {
      title: 'Supprimer l’utilisateur',
      message: `Supprimer définitivement « ${user.username} » ? Cette action est irréversible.`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.delete(user.id).subscribe({
          next: () => this.done('Utilisateur supprimé'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  isSelf(user: AdminUser): boolean {
    return user.username === this.currentUsername;
  }

  private done(message: string): void {
    this.snack.open(message, 'OK', { duration: 3000 });
    this.reload();
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
