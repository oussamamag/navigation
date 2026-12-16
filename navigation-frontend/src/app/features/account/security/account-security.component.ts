import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { PageHeaderComponent } from '../../../shared/page-header/page-header.component';
import { AccountSecurityService } from './account-security.service';
import { MfaSetupResponse, MfaStatus, SessionInfo } from './account-security.models';

/**
 * Self-service "Sécurité du compte" page (SPEC §9.1): TOTP MFA enrollment/disablement, and
 * active-session list/revocation. Reachable from the user menu in the app shell. No RBAC gate
 * beyond being logged in — every action here is scoped to the caller's own account server-side.
 */
@Component({
  selector: 'app-account-security',
  standalone: true,
  imports: [
    DatePipe,
    ReactiveFormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatSnackBarModule,
    MatTooltipModule,
  ],
  templateUrl: './account-security.component.html',
  styleUrl: './account-security.component.scss',
})
export class AccountSecurityComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AccountSecurityService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly snack = inject(MatSnackBar);

  readonly loadingMfa = signal(true);
  readonly mfaStatus = signal<MfaStatus | null>(null);
  readonly enrollment = signal<MfaSetupResponse | null>(null);
  readonly savingMfa = signal(false);
  readonly showDisableForm = signal(false);

  readonly confirmForm = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
  });

  readonly disableForm = this.fb.nonNullable.group({
    currentPassword: ['', Validators.required],
    code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
  });

  readonly loadingSessions = signal(true);
  readonly sessions = signal<SessionInfo[]>([]);
  readonly revokingId = signal<string | null>(null);
  readonly revokingOthers = signal(false);

  ngOnInit(): void {
    this.loadMfaStatus();
    this.loadSessions();
  }

  private loadMfaStatus(): void {
    this.loadingMfa.set(true);
    this.api.getMfaStatus().subscribe({
      next: (s) => {
        this.mfaStatus.set(s);
        this.loadingMfa.set(false);
      },
      error: () => this.loadingMfa.set(false),
    });
  }

  private loadSessions(): void {
    this.loadingSessions.set(true);
    this.api.listSessions().subscribe({
      next: (list) => {
        this.sessions.set(list);
        this.loadingSessions.set(false);
      },
      error: () => this.loadingSessions.set(false),
    });
  }

  startEnrollment(): void {
    this.savingMfa.set(true);
    this.api.setupMfa().subscribe({
      next: (res) => {
        this.savingMfa.set(false);
        this.enrollment.set(res);
        this.confirmForm.reset();
      },
      error: (e) => {
        this.savingMfa.set(false);
        this.fail(e);
      },
    });
  }

  cancelEnrollment(): void {
    this.enrollment.set(null);
    this.confirmForm.reset();
  }

  confirmEnrollment(): void {
    if (this.confirmForm.invalid) {
      return;
    }
    this.savingMfa.set(true);
    this.api.confirmMfa(this.confirmForm.getRawValue().code).subscribe({
      next: () => {
        this.savingMfa.set(false);
        this.enrollment.set(null);
        this.mfaStatus.set({ enabled: true });
        this.snack.open('Double authentification activée', 'OK', { duration: 3000 });
      },
      error: (e) => {
        this.savingMfa.set(false);
        this.fail(e);
      },
    });
  }

  toggleDisableForm(): void {
    this.showDisableForm.set(!this.showDisableForm());
    this.disableForm.reset();
  }

  submitDisable(): void {
    if (this.disableForm.invalid) {
      return;
    }
    const { currentPassword, code } = this.disableForm.getRawValue();
    this.savingMfa.set(true);
    this.api.disableMfa(currentPassword, code).subscribe({
      next: () => {
        this.savingMfa.set(false);
        this.showDisableForm.set(false);
        this.mfaStatus.set({ enabled: false });
        this.snack.open('Double authentification désactivée', 'OK', { duration: 3000 });
      },
      error: (e) => {
        this.savingMfa.set(false);
        this.fail(e);
      },
    });
  }

  revoke(session: SessionInfo): void {
    this.revokingId.set(session.id);
    this.api.revokeSession(session.id).subscribe({
      next: () => {
        this.revokingId.set(null);
        if (session.current) {
          // The very device/tab making this request — nothing left to refresh, go sign in again.
          this.auth.logout();
          this.router.navigate(['/login']);
          return;
        }
        this.sessions.set(this.sessions().filter((s) => s.id !== session.id));
        this.snack.open('Session révoquée', 'OK', { duration: 2500 });
      },
      error: (e) => {
        this.revokingId.set(null);
        this.fail(e);
      },
    });
  }

  revokeOthers(): void {
    this.revokingOthers.set(true);
    this.api.revokeOtherSessions().subscribe({
      next: () => {
        this.revokingOthers.set(false);
        this.loadSessions();
        this.snack.open('Autres sessions déconnectées', 'OK', { duration: 3000 });
      },
      error: (e) => {
        this.revokingOthers.set(false);
        this.fail(e);
      },
    });
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
