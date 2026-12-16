import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import {
  ConfirmDialogComponent,
  ConfirmData,
} from '../../shared/confirm-dialog/confirm-dialog.component';
import { AgentFormDialogComponent, AgentFormData } from './agent-form-dialog.component';
import {
  AgentDetail,
  Certification,
  CertTypeInfo,
  MedicalVisit,
  ServiceInfo,
  Training,
} from './agents.models';
import { AgentsService } from './agents.service';
import { AttachmentUploadDialogComponent } from './attachment-upload-dialog.component';
import {
  CertFormData,
  CertificationFormDialogComponent,
} from './certification-form-dialog.component';
import { ExpiryBadgeComponent } from './expiry-badge.component';
import { MedicalVisitFormDialogComponent } from './medical-visit-form-dialog.component';
import { RenewalHistoryDialogComponent } from './renewal-history-dialog.component';
import { TrainingFormDialogComponent } from './training-form-dialog.component';

@Component({
  selector: 'app-agent-detail',
  standalone: true,
  imports: [
    RouterLink,
    ExpiryBadgeComponent,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatMenuModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './agent-detail.component.html',
  styleUrl: './agent-detail.component.scss',
})
export class AgentDetailComponent implements OnInit {
  private readonly api = inject(AgentsService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly agent = signal<AgentDetail | null>(null);
  readonly loading = signal(true);
  readonly certColumns = ['type', 'reference', 'issueDate', 'expiryDate', 'status', 'attachment', 'actions'];
  readonly canUpdate = this.auth.hasPermission('AGENTS:UPDATE');
  readonly canDelete = this.auth.hasPermission('AGENTS:DELETE');

  readonly medicalVisits = signal<MedicalVisit[]>([]);
  readonly medicalVisitsLoading = signal(true);
  readonly trainings = signal<Training[]>([]);
  readonly trainingsLoading = signal(true);

  private types: CertTypeInfo[] = [];
  private services: ServiceInfo[] = [];
  private id!: string;

  ngOnInit(): void {
    this.id = this.route.snapshot.paramMap.get('id')!;
    this.api.listCertificationTypes().subscribe({ next: (t) => (this.types = t) });
    this.api.listServices().subscribe({ next: (s) => (this.services = s) });
    this.load();
    if (this.canUpdate) {
      // Visites médicales = données de santé : le serveur ne les donne qu'à AGENTS:UPDATE.
      this.loadMedicalVisits();
    }
    this.loadTrainings();
  }

  load(): void {
    this.loading.set(true);
    this.api.getAgent(this.id).subscribe({
      next: (a) => {
        this.agent.set(a);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.snack.open('Agent introuvable', 'Fermer', { duration: 4000 });
        this.router.navigate(['/agents']);
      },
    });
  }

  // --- Medical visits ---------------------------------------------------------

  loadMedicalVisits(): void {
    this.medicalVisitsLoading.set(true);
    this.api.listMedicalVisits(this.id).subscribe({
      next: (v) => {
        this.medicalVisits.set(v);
        this.medicalVisitsLoading.set(false);
      },
      error: () => this.medicalVisitsLoading.set(false),
    });
  }

  addMedicalVisit(): void {
    this.dialog.open(MedicalVisitFormDialogComponent).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.addMedicalVisit(this.id, payload).subscribe({
          next: () => {
            this.snack.open('Visite médicale ajoutée', 'OK', { duration: 2500 });
            this.loadMedicalVisits();
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  deleteMedicalVisit(visit: MedicalVisit): void {
    const confirm: ConfirmData = {
      title: 'Supprimer la visite médicale',
      message: `Supprimer la visite du ${visit.visitDate} ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.deleteMedicalVisit(visit.id).subscribe({
          next: () => {
            this.snack.open('Visite médicale supprimée', 'OK', { duration: 2500 });
            this.loadMedicalVisits();
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  // --- Trainings ----------------------------------------------------------------

  loadTrainings(): void {
    this.trainingsLoading.set(true);
    this.api.listTrainings(this.id).subscribe({
      next: (t) => {
        this.trainings.set(t);
        this.trainingsLoading.set(false);
      },
      error: () => this.trainingsLoading.set(false),
    });
  }

  addTraining(): void {
    this.dialog.open(TrainingFormDialogComponent).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.addTraining(this.id, payload).subscribe({
          next: () => {
            this.snack.open('Formation ajoutée', 'OK', { duration: 2500 });
            this.loadTrainings();
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  deleteTraining(training: Training): void {
    const confirm: ConfirmData = {
      title: 'Supprimer la formation',
      message: `Supprimer « ${training.title} » ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.deleteTraining(training.id).subscribe({
          next: () => {
            this.snack.open('Formation supprimée', 'OK', { duration: 2500 });
            this.loadTrainings();
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  // --- Certification attachments & renewal history -----------------------------

  uploadAttachment(cert: Certification): void {
    this.dialog.open(AttachmentUploadDialogComponent).afterClosed().subscribe((file: File | undefined) => {
      if (file) {
        this.api.uploadAttachment(cert.id, file).subscribe({
          next: () => this.done('Justificatif joint'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  downloadAttachment(cert: Certification): void {
    this.api.downloadAttachment(cert.id, cert.attachmentFileName ?? 'justificatif').subscribe({
      error: () =>
        this.snack.open('Téléchargement impossible : fichier introuvable.', 'Fermer', {
          duration: 5000,
        }),
    });
  }

  showRenewalHistory(cert: Certification): void {
    this.api.renewals(cert.id).subscribe({
      next: (renewals) =>
        this.dialog.open(RenewalHistoryDialogComponent, {
          data: { typeName: cert.typeName, renewals },
        }),
      error: (e) => this.fail(e),
    });
  }

  editAgent(): void {
    const data: AgentFormData = { mode: 'edit', services: this.services, agent: this.agent()! };
    this.dialog.open(AgentFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.updateAgent(this.id, payload).subscribe({
          next: () => this.done('Agent mis à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  deleteAgent(): void {
    const a = this.agent()!;
    const confirm: ConfirmData = {
      title: 'Supprimer l’agent',
      message: `Supprimer « ${a.firstName} ${a.lastName} » et ses certifications ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.deleteAgent(this.id).subscribe({
          next: () => {
            this.snack.open('Agent supprimé', 'OK', { duration: 2500 });
            this.router.navigate(['/agents']);
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  addCert(): void {
    const data: CertFormData = { types: this.types };
    this.dialog.open(CertificationFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.addCertification(this.id, payload).subscribe({
          next: () => this.done('Certification ajoutée'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  editCert(cert: Certification): void {
    const data: CertFormData = { types: this.types, certification: cert };
    this.dialog.open(CertificationFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.updateCertification(cert.id, payload).subscribe({
          next: () => this.done('Certification mise à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  deleteCert(cert: Certification): void {
    const confirm: ConfirmData = {
      title: 'Supprimer la certification',
      message: `Supprimer « ${cert.typeName} » ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.deleteCertification(cert.id).subscribe({
          next: () => this.done('Certification supprimée'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  private done(message: string): void {
    this.snack.open(message, 'OK', { duration: 2500 });
    this.load();
  }

  private fail(err: { error?: { detail?: string } }): void {
    this.snack.open(err?.error?.detail ?? 'Opération impossible', 'Fermer', { duration: 5000 });
  }
}
