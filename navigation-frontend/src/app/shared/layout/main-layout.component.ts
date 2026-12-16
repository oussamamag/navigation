import { HttpClient } from '@angular/common/http';
import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { MatBadgeModule } from '@angular/material/badge';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { SwUpdate, VersionReadyEvent } from '@angular/service-worker';
import { filter, interval, map, startWith, switchMap } from 'rxjs';
import { AlertsService } from '../../features/alerts/alerts.service';
import { AuthService } from '../../core/services/auth.service';
import { ConnectivityService } from '../../core/services/connectivity.service';
import { OfflineQueueService } from '../../core/services/offline-queue.service';
import { ThemeMode, ThemeService } from '../../core/services/theme.service';
import { NAV_ITEMS } from '../navigation';
import { ChangePasswordDialogComponent } from './change-password-dialog.component';
import { environment } from '../../../environments/environment';

/** How often the shell re-checks the open-alerts count (SPEC §19.1 — staff keep this tab open all day). */
const ALERTS_POLL_MS = 15_000;

/** Application shell: dark icon sidebar + top bar, matching the cahier page-1 mockup. */
@Component({
  selector: 'app-main-layout',
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatSidenavModule,
    MatToolbarModule,
    MatListModule,
    MatIconModule,
    MatButtonModule,
    MatBadgeModule,
    MatMenuModule,
    MatTooltipModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './main-layout.component.html',
  styleUrl: './main-layout.component.scss',
})
export class MainLayoutComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly alerts = inject(AlertsService);
  private readonly router = inject(Router);
  private readonly breakpoints = inject(BreakpointObserver);
  private readonly connectivity = inject(ConnectivityService);
  private readonly queue = inject(OfflineQueueService);
  private readonly swUpdate = inject(SwUpdate);
  private readonly destroyRef = inject(DestroyRef);
  private readonly theme = inject(ThemeService);
  private readonly dialog = inject(MatDialog);
  private readonly http = inject(HttpClient);
  private readonly snack = inject(MatSnackBar);

  readonly user = this.auth.user;
  readonly themeMode = this.theme.mode;
  readonly openAlerts = signal(0);

  /** Degraded-network state surfaced in the shell. */
  readonly online = this.connectivity.online;
  readonly pendingSync = this.queue.pendingCount;
  readonly syncStatus = this.queue.status;
  readonly syncError = this.queue.lastError;
  /** True once the service worker has a newer app version staged and ready to activate. */
  readonly updateReady = signal(false);

  /** Hide items the user lacks permission for (cosmetic; backend still enforces). */
  readonly navItems = NAV_ITEMS.filter((item) => !item.perm || this.auth.hasPermission(item.perm));

  /** Below ~960px the sidebar becomes an overlay drawer with a hamburger toggle. */
  readonly isCompact = toSignal(
    this.breakpoints.observe(['(max-width: 960px)']).pipe(map((s) => s.matches)),
    { initialValue: false },
  );

  ngOnInit(): void {
    if (this.auth.hasPermission('ALERTS:READ')) {
      // Re-poll rather than fetch once: an alert raised after page load must still surface
      // without the user having to reload — this is a staffed ops dashboard, not a static page.
      interval(ALERTS_POLL_MS)
        .pipe(startWith(0), switchMap(() => this.alerts.count()), takeUntilDestroyed(this.destroyRef))
        .subscribe({ next: (c) => this.openAlerts.set(c.open) });
    }

    // App-update prompt. Guarded by isEnabled so it no-ops cleanly in dev (SW disabled).
    if (this.swUpdate.isEnabled) {
      this.swUpdate.versionUpdates
        .pipe(
          filter((e): e is VersionReadyEvent => e.type === 'VERSION_READY'),
          takeUntilDestroyed(this.destroyRef),
        )
        .subscribe(() => this.updateReady.set(true));
    }
  }

  /** Activate the staged service-worker version and reload into it. */
  reloadForUpdate(): void {
    this.swUpdate.activateUpdate().then(() => document.location.reload());
  }

  /** On mobile, close the overlay drawer after tapping a destination. */
  onNavigate(drawer: { close: () => void }): void {
    if (this.isCompact()) {
      drawer.close();
    }
  }

  setThemeMode(mode: ThemeMode): void {
    this.theme.setMode(mode);
  }

  openAlertsPage(): void {
    this.router.navigate(['/alerts']);
  }

  changePassword(): void {
    this.dialog
      .open(ChangePasswordDialogComponent)
      .afterClosed()
      .subscribe((result: { currentPassword: string; newPassword: string } | undefined) => {
        if (!result) {
          return;
        }
        this.http.put(`${environment.apiUrl}/api/v1/users/me/password`, result).subscribe({
          next: () => this.snack.open('Mot de passe modifié', 'OK', { duration: 2500 }),
          error: (e) =>
            this.snack.open(e?.error?.detail ?? 'Modification impossible', 'Fermer', {
              duration: 5000,
            }),
        });
      });
  }

  logout(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
