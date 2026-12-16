import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatChipsModule } from '@angular/material/chips';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { Subject, debounceTime } from 'rxjs';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { DocumentFormDialogComponent, DocumentFormData } from './document-form-dialog.component';
import {
  AIS_TYPES,
  DocumentCategory,
  DocumentRow,
  DocumentSearchFilters,
  VALIDATION_STATE_LABELS,
  VALIDATION_STATES,
} from './documents.models';
import { DocumentsService } from './documents.service';

type DateField = 'created' | 'published';

@Component({
  selector: 'app-document-library',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    MatCardModule,
    MatTableModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatCheckboxModule,
    MatButtonModule,
    MatIconModule,
    MatChipsModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './document-library.component.html',
  styleUrl: './document-library.component.scss',
})
export class DocumentLibraryComponent implements OnInit {
  private readonly api = inject(DocumentsService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);

  readonly docs = signal<DocumentRow[]>([]);
  readonly categories = signal<DocumentCategory[]>([]);
  readonly loading = signal(true);
  readonly columns = [
    'title', 'aisType', 'state', 'reference', 'effective', 'expiry', 'revision', 'versions', 'actions',
  ];
  readonly aisTypes = AIS_TYPES;
  readonly validationStates = VALIDATION_STATES;
  readonly stateLabels = VALIDATION_STATE_LABELS;
  readonly canCreate = this.auth.hasPermission('DOCUMENTS:CREATE');

  private query = '';
  private category = '';
  private aisType = '';
  private validationState = '';
  private readonly search$ = new Subject<void>();

  // Date-range filter (SPEC §8.6 "recherche avancée"): one pair of pickers, applied to either the
  // document's creation date or the date it was published, selected via dateField.
  includeArchived = false;
  dateField: DateField = 'created';
  dateFrom: string | null = null;
  dateTo: string | null = null;

  ngOnInit(): void {
    this.api.listCategories().subscribe({ next: (c) => this.categories.set(c) });
    this.search$.pipe(debounceTime(300)).subscribe(() => this.reload());
    this.reload();
  }

  reload(): void {
    this.loading.set(true);
    const filters: DocumentSearchFilters = {
      query: this.query,
      category: this.category,
      aisType: this.aisType as DocumentSearchFilters['aisType'],
      validationState: this.validationState as DocumentSearchFilters['validationState'],
      includeArchived: this.includeArchived,
      createdFrom: this.dateField === 'created' ? this.dateFrom : null,
      createdTo: this.dateField === 'created' ? this.dateTo : null,
      publishedFrom: this.dateField === 'published' ? this.dateFrom : null,
      publishedTo: this.dateField === 'published' ? this.dateTo : null,
    };
    this.api.search(filters).subscribe({
      next: (d) => {
        this.docs.set(d);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  onQuery(value: string): void {
    this.query = value.trim();
    this.search$.next();
  }

  onCategory(value: string): void {
    this.category = value;
    this.reload();
  }

  onAisType(value: string): void {
    this.aisType = value;
    this.reload();
  }

  onValidationState(value: string): void {
    this.validationState = value;
    this.reload();
  }

  onIncludeArchived(value: boolean): void {
    this.includeArchived = value;
    this.reload();
  }

  onDateField(value: DateField): void {
    this.dateField = value;
    if (this.dateFrom || this.dateTo) {
      this.reload();
    }
  }

  onDateFrom(value: string): void {
    this.dateFrom = value || null;
    this.reload();
  }

  onDateTo(value: string): void {
    this.dateTo = value || null;
    this.reload();
  }

  stateClass(state: string): string {
    return `state-${state.toLowerCase().replace('_', '-')}`;
  }

  stateLabel(state: string): string {
    return VALIDATION_STATE_LABELS[state as keyof typeof VALIDATION_STATE_LABELS] ?? state;
  }

  open(doc: DocumentRow): void {
    this.router.navigate(['/ais', doc.id]);
  }

  downloadLatest(doc: DocumentRow, event: Event): void {
    event.stopPropagation();
    this.api.download(doc.id, null, doc.latestFileName ?? 'document').subscribe({
      error: () =>
        this.snack.open('Téléchargement impossible : fichier introuvable.', 'Fermer', {
          duration: 5000,
        }),
    });
  }

  upload(): void {
    const data: DocumentFormData = { mode: 'create', categories: this.categories() };
    this.dialog.open(DocumentFormDialogComponent, { data }).afterClosed().subscribe((res) => {
      if (res?.file) {
        this.api.upload(res.meta, res.file).subscribe({
          next: () => {
            this.snack.open('Document déposé', 'OK', { duration: 2500 });
            this.reload();
          },
          error: (e) => this.snack.open(e?.error?.detail ?? 'Dépôt impossible', 'Fermer', { duration: 5000 }),
        });
      }
    });
  }
}
