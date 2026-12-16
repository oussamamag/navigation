import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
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
import { AddVersionDialogComponent } from './add-version-dialog.component';
import { DelegationDialogComponent } from './delegation-dialog.component';
import { DistributeDialogComponent } from './distribute-dialog.component';
import { DocumentFormDialogComponent, DocumentFormData } from './document-form-dialog.component';
import {
  AccessLogEntry,
  DelegationResponse,
  DocumentCategory,
  DocumentDetail,
  DocumentKeyInfo,
  DocumentSummary,
  KeyInfoItem,
  ReceiptStatus,
  ValidationState,
  ValidationStep,
  VALIDATION_STATE_LABELS,
} from './documents.models';
import { DocumentsService } from './documents.service';
import {
  TransitionCommentData,
  TransitionCommentDialogComponent,
} from './transition-comment-dialog.component';

type TransitionEndpoint =
  | 'submit'
  | 'start-review'
  | 'approve'
  | 'reject'
  | 'publish'
  | 'return-to-draft'
  | 'archive';

/** A workflow action offered for the current state, already filtered by the caller's permission. */
interface WorkflowAction {
  endpoint: TransitionEndpoint;
  label: string;
  icon: string;
  requireComment: boolean;
  danger: boolean;
}

@Component({
  selector: 'app-document-detail',
  standalone: true,
  imports: [
    DatePipe,
    RouterLink,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatChipsModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './document-detail.component.html',
  styleUrl: './document-detail.component.scss',
})
export class DocumentDetailComponent implements OnInit {
  private readonly api = inject(DocumentsService);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly auth = inject(AuthService);

  readonly doc = signal<DocumentDetail | null>(null);
  readonly loading = signal(true);
  readonly receipts = signal<ReceiptStatus | null>(null);
  readonly history = signal<ValidationStep[]>([]);
  readonly delegations = signal<DelegationResponse[]>([]);
  readonly summary = signal<DocumentSummary | null>(null);
  readonly summarizing = signal(false);
  readonly keyInfo = signal<DocumentKeyInfo | null>(null);
  readonly extracting = signal(false);
  /** Key information grouped by category, in the order the server returns them. */
  readonly keyInfoGroups = computed(() => {
    const groups: { category: string; items: KeyInfoItem[] }[] = [];
    for (const item of this.keyInfo()?.items ?? []) {
      let g = groups.find((x) => x.category === item.category);
      if (!g) {
        g = { category: item.category, items: [] };
        groups.push(g);
      }
      g.items.push(item);
    }
    return groups;
  });
  readonly accessLog = signal<AccessLogEntry[]>([]);
  readonly versionColumns = ['version', 'file', 'size', 'uploadedBy', 'uploadedAt', 'note', 'actions'];
  readonly recipientColumns = ['userLogin', 'read', 'readAt'];
  readonly accessLogColumns = ['username', 'action', 'versionNumber', 'occurredAt'];
  readonly stateLabels = VALIDATION_STATE_LABELS;
  readonly canUpdate = this.auth.hasPermission('DOCUMENTS:UPDATE');
  readonly canDelete = this.auth.hasPermission('DOCUMENTS:DELETE');
  readonly canDistribute =
    this.auth.hasPermission('DOCUMENTS:CREATE') || this.auth.hasPermission('DOCUMENTS:VALIDATE');
  readonly canViewReceipts = this.auth.hasPermission('DOCUMENTS:VALIDATE');
  readonly canValidate = this.auth.hasPermission('DOCUMENTS:VALIDATE');
  readonly canAuthor =
    this.auth.hasPermission('DOCUMENTS:CREATE') || this.auth.hasPermission('DOCUMENTS:UPDATE');

  private categories: DocumentCategory[] = [];
  private id!: string;

  ngOnInit(): void {
    this.id = this.route.snapshot.paramMap.get('id')!;
    this.api.listCategories().subscribe({ next: (c) => (this.categories = c) });
    this.load();
    this.loadHistory();
    if (this.canViewReceipts) {
      this.loadReceipts();
      this.loadAccessLog();
    }
    if (this.canValidate) {
      this.loadDelegations();
    }
  }

  /** State-machine actions available for the current state, filtered by the caller's permission. */
  availableActions(): WorkflowAction[] {
    const d = this.doc();
    if (!d) return [];
    const actions: WorkflowAction[] = [];
    switch (d.validationState) {
      case 'DRAFT':
        if (this.canAuthor) {
          actions.push({ endpoint: 'submit', label: 'Soumettre', icon: 'send', requireComment: false, danger: false });
        }
        break;
      case 'SUBMITTED':
        if (this.canValidate) {
          actions.push({ endpoint: 'start-review', label: 'Prendre en revue', icon: 'rate_review', requireComment: false, danger: false });
        }
        if (this.canAuthor) {
          actions.push({ endpoint: 'return-to-draft', label: 'Retirer', icon: 'undo', requireComment: false, danger: false });
        }
        break;
      case 'UNDER_REVIEW':
        if (this.canValidate) {
          actions.push({ endpoint: 'approve', label: 'Approuver', icon: 'check_circle', requireComment: false, danger: false });
          actions.push({ endpoint: 'reject', label: 'Rejeter', icon: 'cancel', requireComment: true, danger: true });
        }
        break;
      case 'APPROVED':
        if (this.canValidate) {
          actions.push({ endpoint: 'publish', label: 'Publier', icon: 'publish', requireComment: false, danger: false });
        }
        break;
      case 'REJECTED':
        if (this.canAuthor) {
          actions.push({ endpoint: 'return-to-draft', label: 'Revenir au brouillon', icon: 'undo', requireComment: false, danger: false });
        }
        if (this.canValidate) {
          actions.push({ endpoint: 'archive', label: 'Archiver', icon: 'archive', requireComment: false, danger: true });
        }
        break;
      case 'PUBLISHED':
        if (this.canValidate) {
          actions.push({ endpoint: 'archive', label: 'Archiver', icon: 'archive', requireComment: false, danger: true });
        }
        break;
      default:
        break;
    }
    return actions;
  }

  runAction(action: WorkflowAction): void {
    const data: TransitionCommentData = {
      title: action.label,
      confirmLabel: action.label,
      requireComment: action.requireComment,
      danger: action.danger,
      hint: action.requireComment ? 'Motif du rejet' : undefined,
    };
    this.dialog
      .open(TransitionCommentDialogComponent, { data })
      .afterClosed()
      .subscribe((comment: string | null | undefined) => {
        // undefined = cancelled; null = confirmed with no comment.
        if (comment === undefined) {
          return;
        }
        this.api.transition(this.id, action.endpoint, comment).subscribe({
          next: (res) => {
            this.snack.open(`Statut : ${this.stateLabels[res.state]}`, 'OK', { duration: 2500 });
            this.load();
            this.loadHistory();
          },
          error: (e) => this.fail(e),
        });
      });
  }

  loadHistory(): void {
    this.api.validationHistory(this.id).subscribe({ next: (h) => this.history.set(h) });
  }

  loadDelegations(): void {
    this.api.delegations(this.id).subscribe({ next: (d) => this.delegations.set(d) });
  }

  addDelegation(): void {
    this.dialog
      .open(DelegationDialogComponent)
      .afterClosed()
      .subscribe((request) => {
        if (request) {
          this.api.createDelegation(this.id, request).subscribe({
            next: () => {
              this.snack.open('Délégation créée', 'OK', { duration: 2500 });
              this.loadDelegations();
            },
            error: (e) => this.fail(e),
          });
        }
      });
  }

  revokeDelegation(d: DelegationResponse): void {
    this.api.revokeDelegation(d.id).subscribe({
      next: () => {
        this.snack.open('Délégation révoquée', 'OK', { duration: 2500 });
        this.loadDelegations();
      },
      error: (e) => this.fail(e),
    });
  }

  stateClass(state: ValidationState): string {
    return `state-${state.toLowerCase().replace('_', '-')}`;
  }

  load(): void {
    this.loading.set(true);
    this.api.get(this.id).subscribe({
      next: (d) => {
        this.doc.set(d);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
        this.snack.open('Document introuvable', 'Fermer', { duration: 4000 });
        this.router.navigate(['/ais']);
      },
    });
  }

  fileSize(bytes: number): string {
    if (bytes < 1024) return `${bytes} o`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} Ko`;
    return `${(bytes / 1024 / 1024).toFixed(1)} Mo`;
  }

  summarize(): void {
    this.summarizing.set(true);
    this.summary.set(null);
    // Réponse progressive : la carte apparaît au premier mot et le texte grandit au fil de l'écriture.
    let pending: DocumentSummary | null = null;
    this.api.summarizeStream(this.id).subscribe({
      next: (e) => {
        switch (e.type) {
          case 'meta':
            pending = {
              conversationId: '',
              documentId: String(e['documentId'] ?? this.id),
              documentTitle: String(e['documentTitle'] ?? ''),
              summary: '',
              truncated: Boolean(e['truncated']),
              provider: e.provider,
              model: e.model,
            };
            break;
          case 'token':
            if (this.summarizing()) {
              this.summarizing.set(false);
              this.summary.set(pending);
            }
            this.summary.update((s) => (s ? { ...s, summary: s.summary + e.text } : s));
            break;
          case 'done':
            this.summarizing.set(false);
            this.summary.update((s) =>
              s ? { ...s, conversationId: e.conversationId, unverified: e.unverified ?? [] } : s,
            );
            break;
          case 'error':
            this.summarizing.set(false);
            this.snack.open(e.message, 'Fermer', { duration: 5000 });
            break;
        }
      },
      error: (e) => {
        this.summarizing.set(false);
        this.fail(e);
      },
      complete: () => this.summarizing.set(false),
    });
  }

  extractKeyInfo(): void {
    this.extracting.set(true);
    this.keyInfo.set(null);
    this.api.keyInfo(this.id).subscribe({
      next: (k) => {
        this.keyInfo.set(k);
        this.extracting.set(false);
      },
      error: (e) => {
        this.extracting.set(false);
        this.fail(e);
      },
    });
  }

  download(version: number, fileName: string): void {
    this.api.download(this.id, version, fileName).subscribe({
      error: () =>
        this.snack.open('Téléchargement impossible : fichier introuvable.', 'Fermer', {
          duration: 5000,
        }),
    });
  }

  editMeta(): void {
    const data: DocumentFormData = { mode: 'edit', categories: this.categories, document: this.doc()! };
    this.dialog.open(DocumentFormDialogComponent, { data }).afterClosed().subscribe((res) => {
      if (res?.meta) {
        this.api.updateMetadata(this.id, res.meta).subscribe({
          next: () => this.done('Document mis à jour'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  loadReceipts(): void {
    this.api.receiptStatus(this.id).subscribe({ next: (r) => this.receipts.set(r) });
  }

  loadAccessLog(): void {
    this.api.accessLog(this.id).subscribe({ next: (log) => this.accessLog.set(log) });
  }

  distribute(): void {
    this.dialog.open(DistributeDialogComponent).afterClosed().subscribe((request) => {
      if (request) {
        this.api.distribute(this.id, request).subscribe({
          next: (created) => {
            this.snack.open(`${created.length} cible(s) ajoutée(s)`, 'OK', { duration: 2500 });
            if (this.canViewReceipts) {
              this.loadReceipts();
            }
          },
          error: (e) => this.fail(e),
        });
      }
    });
  }

  addVersion(): void {
    this.dialog.open(AddVersionDialogComponent).afterClosed().subscribe((res) => {
      if (res?.file) {
        this.api.addVersion(this.id, res.file, res.note).subscribe({
          next: () => this.done('Nouvelle version déposée'),
          error: (e) => this.fail(e),
        });
      }
    });
  }

  remove(): void {
    const confirm: ConfirmData = {
      title: 'Supprimer le document',
      message: `Supprimer « ${this.doc()!.title} » et toutes ses versions ?`,
      confirmLabel: 'Supprimer',
      danger: true,
    };
    this.dialog.open(ConfirmDialogComponent, { data: confirm }).afterClosed().subscribe((ok) => {
      if (ok) {
        this.api.delete(this.id).subscribe({
          next: () => {
            this.snack.open('Document supprimé', 'OK', { duration: 2500 });
            this.router.navigate(['/ais']);
          },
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
