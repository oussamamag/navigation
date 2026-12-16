import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { AuthService } from '../../../core/services/auth.service';
import { PageHeaderComponent } from '../../../shared/page-header/page-header.component';
import { AdminSettingsService } from './settings.service';

/**
 * Administration — threshold settings (SPEC §3.11/§9.3 "configuration des alertes" + "gestion
 * des seuils statistiques") plus the outbound webhook (cahier des charges §9.5 "intégration
 * possible avec systèmes tiers"). The threshold groups used to be hardcoded in application.yml;
 * they are now DB-backed and take effect on the next scheduled scan (AlertGenerator /
 * AnomalyDetector), no restart required. The webhook is read by {@code WebhookNotifier} the next
 * time a CRITICAL alert is raised — also no restart required.
 */
@Component({
  selector: 'app-admin-settings',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatSlideToggleModule,
    MatSnackBarModule,
  ],
  templateUrl: './settings.component.html',
  styleUrl: './settings.component.scss',
})
export class AdminSettingsComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(AdminSettingsService);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly canUpdate = this.auth.hasPermission('ADMIN:UPDATE');
  readonly loading = signal(true);
  readonly savingAlerts = signal(false);
  readonly savingAnomalies = signal(false);
  readonly savingWebhook = signal(false);
  /** True once the server reports a secret is already stored — never shown, only acknowledged. */
  readonly webhookSecretConfigured = signal(false);

  readonly alertForm = this.fb.nonNullable.group({
    certificationsExpiryWarningDays: [30, [Validators.required, Validators.min(1), Validators.max(365)]],
    aisExpiryWarningDays: [30, [Validators.required, Validators.min(1), Validators.max(365)]],
    medicalVisitDueWarningDays: [30, [Validators.required, Validators.min(1), Validators.max(365)]],
    documentRetentionDays: [1095, [Validators.required, Validators.min(30), Validators.max(3650)]],
  });

  readonly anomalyForm = this.fb.nonNullable.group({
    lookbackDays: [30, [Validators.required, Validators.min(1), Validators.max(365)]],
    outlierSigma: [3.0, [Validators.required, Validators.min(0.1), Validators.max(10)]],
    minDelayMinutes: [60, [Validators.required, Validators.min(0), Validators.max(1440)]],
  });

  /**
   * {@code secret} is write-only: always blank on load (the server never returns it), and blank on
   * submit means "keep the previously stored secret" — see {@link AdminSettingsService}.
   */
  readonly webhookForm = this.fb.nonNullable.group({
    enabled: [false],
    targetUrl: [''],
    secret: [''],
  });

  ngOnInit(): void {
    if (!this.canUpdate) {
      this.alertForm.disable();
      this.anomalyForm.disable();
      this.webhookForm.disable();
    }
    this.loading.set(true);
    this.api.getAlertSettings().subscribe({
      next: (s) => this.alertForm.patchValue(s),
    });
    this.api.getAnomalySettings().subscribe({
      next: (s) => this.anomalyForm.patchValue(s),
    });
    this.api.getWebhookSettings().subscribe({
      next: (s) => {
        this.webhookForm.patchValue({ enabled: s.enabled, targetUrl: s.targetUrl ?? '' });
        this.webhookSecretConfigured.set(s.secretConfigured);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  saveAlertSettings(): void {
    if (this.alertForm.invalid) {
      return;
    }
    this.savingAlerts.set(true);
    this.api.updateAlertSettings(this.alertForm.getRawValue()).subscribe({
      next: () => {
        this.savingAlerts.set(false);
        this.snack.open('Seuils d’alerte enregistrés', 'OK', { duration: 3000 });
      },
      error: (e) => {
        this.savingAlerts.set(false);
        this.fail(e);
      },
    });
  }

  saveAnomalySettings(): void {
    if (this.anomalyForm.invalid) {
      return;
    }
    this.savingAnomalies.set(true);
    this.api.updateAnomalySettings(this.anomalyForm.getRawValue()).subscribe({
      next: () => {
        this.savingAnomalies.set(false);
        this.snack.open('Seuils statistiques enregistrés', 'OK', { duration: 3000 });
      },
      error: (e) => {
        this.savingAnomalies.set(false);
        this.fail(e);
      },
    });
  }

  saveWebhookSettings(): void {
    const { enabled, targetUrl, secret } = this.webhookForm.getRawValue();
    if (enabled && !targetUrl.trim()) {
      this.snack.open('Une URL cible est requise pour activer le webhook.', 'Fermer', {
        duration: 4000,
      });
      return;
    }
    this.savingWebhook.set(true);
    this.api
      .updateWebhookSettings({
        enabled,
        targetUrl: targetUrl.trim() || null,
        secret: secret.trim() || undefined,
      })
      .subscribe({
        next: (s) => {
          this.savingWebhook.set(false);
          this.webhookSecretConfigured.set(s.secretConfigured);
          this.webhookForm.patchValue({ secret: '' }); // never redisplay what was just sent
          this.snack.open('Webhook enregistré', 'OK', { duration: 3000 });
        },
        error: (e) => {
          this.savingWebhook.set(false);
          this.fail(e);
        },
      });
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
