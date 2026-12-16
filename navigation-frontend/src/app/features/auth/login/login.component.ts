import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
  ],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  readonly loading = signal(false);
  readonly error = signal<string | null>(null);
  readonly hide = signal(true);

  /** SPEC §9.1 MFA: once the password step succeeds for an MFA-enabled account, a second,
   * 6-digit-code step is required before a real session is created. */
  readonly step = signal<'credentials' | 'mfa'>('credentials');
  private mfaToken: string | null = null;

  readonly form = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  readonly mfaForm = this.fb.nonNullable.group({
    code: ['', [Validators.required, Validators.pattern(/^\d{6}$/)]],
  });

  submit(): void {
    if (this.form.invalid || this.loading()) {
      return;
    }
    this.loading.set(true);
    this.error.set(null);

    this.auth.login(this.form.getRawValue()).subscribe({
      next: (res) => {
        this.loading.set(false);
        if (res.status === 'MFA_REQUIRED' && res.mfaChallenge) {
          this.mfaToken = res.mfaChallenge.mfaToken;
          this.step.set('mfa');
          return;
        }
        this.navigateAfterLogin();
      },
      error: (err) => {
        this.loading.set(false);
        if (err?.status === 401) {
          this.error.set('Identifiants invalides.');
        } else if (err?.status === 423 && err?.error?.detail) {
          // Account lockout (brute-force protection) — surface the server's own French message.
          this.error.set(err.error.detail);
        } else {
          this.error.set('Connexion impossible. Vérifiez que le serveur est démarré.');
        }
      },
    });
  }

  submitMfaCode(): void {
    if (this.mfaForm.invalid || this.loading() || !this.mfaToken) {
      return;
    }
    this.loading.set(true);
    this.error.set(null);

    this.auth.verifyMfa({ mfaToken: this.mfaToken, code: this.mfaForm.getRawValue().code }).subscribe({
      next: () => {
        this.loading.set(false);
        this.navigateAfterLogin();
      },
      error: (err) => {
        this.loading.set(false);
        if (err?.status === 423 && err?.error?.detail) {
          this.error.set(err.error.detail);
        } else if (err?.status === 401) {
          this.error.set('Code invalide ou session MFA expirée.');
        } else {
          this.error.set('Vérification impossible. Vérifiez que le serveur est démarré.');
        }
      },
    });
  }

  /** Abandon the MFA step and go back to re-enter credentials (e.g. challenge token expired). */
  backToCredentials(): void {
    this.mfaToken = null;
    this.mfaForm.reset();
    this.error.set(null);
    this.step.set('credentials');
  }

  private navigateAfterLogin(): void {
    const returnUrl = this.route.snapshot.queryParamMap.get('returnUrl') || '/dashboard';
    this.router.navigateByUrl(returnUrl);
  }
}
