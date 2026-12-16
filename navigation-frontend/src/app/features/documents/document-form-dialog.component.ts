import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { AiService } from '../ai-assistant/ai.service';
import { ClassificationSuggestion } from '../ai-assistant/ai.models';
import { AIS_TYPES, DocumentCategory, DocumentDetail, DocumentMetadata } from './documents.models';

export interface DocumentFormData {
  mode: 'create' | 'edit';
  categories: DocumentCategory[];
  document?: DocumentDetail;
}

@Component({
  selector: 'app-document-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    MatSnackBarModule,
    MatTooltipModule,
  ],
  templateUrl: './document-form-dialog.component.html',
  styleUrl: './document-form-dialog.component.scss',
})
export class DocumentFormDialogComponent {
  private readonly fb = inject(FormBuilder);
  readonly data = inject<DocumentFormData>(MAT_DIALOG_DATA);
  private readonly ref = inject(MatDialogRef<DocumentFormDialogComponent>);
  private readonly ai = inject(AiService);
  private readonly snack = inject(MatSnackBar);

  readonly isCreate = this.data.mode === 'create';
  readonly file = signal<File | null>(null);
  readonly submitted = signal(false);
  readonly aisTypes = AIS_TYPES;

  /** SPEC §8.8 "classification automatique de contenus" — a suggestion only; the author accepts
   * or overrides it (human-in-the-loop, never auto-assigned). */
  readonly classifying = signal(false);
  readonly suggestion = signal<ClassificationSuggestion | null>(null);

  readonly form = this.fb.nonNullable.group({
    title: [this.data.document?.title ?? '', [Validators.required]],
    categoryCode: [this.data.document?.categoryCode ?? '', [Validators.required]],
    description: [this.data.document?.description ?? ''],
    tags: [(this.data.document?.tags ?? []).join(', ')],
    aisType: [this.data.document?.aisType ?? 'OTHER'],
    reference: [this.data.document?.reference ?? ''],
    effectiveDate: [this.data.document?.effectiveDate ?? ''],
    expiryDate: [this.data.document?.expiryDate ?? ''],
    revision: [this.data.document?.revision ?? ''],
  });

  onFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.file.set(input.files?.[0] ?? null);
    // A new file invalidates any earlier suggestion — it was based on a different (or no) file.
    this.suggestion.set(null);
  }

  /** Suggest a category from the content — create mode uses the picked file, edit mode re-reads
   * the document's already-stored content. Never applied automatically. */
  suggestCategory(): void {
    if (this.isCreate) {
      const file = this.file();
      if (!file) {
        return;
      }
      this.classifying.set(true);
      this.ai.classifyUpload(this.form.controls.title.value, file).subscribe({
        next: (s) => this.onSuggestion(s),
        error: (e) => this.onSuggestionError(e),
      });
    } else {
      this.classifying.set(true);
      this.ai.classifyDocument(this.data.document!.id).subscribe({
        next: (s) => this.onSuggestion(s),
        error: (e) => this.onSuggestionError(e),
      });
    }
  }

  /** The author explicitly accepts the suggestion — it is never pre-selected on its own. */
  applySuggestion(): void {
    const s = this.suggestion();
    if (s?.recognized && s.suggestedCategoryCode) {
      this.form.controls.categoryCode.setValue(s.suggestedCategoryCode);
    }
  }

  dismissSuggestion(): void {
    this.suggestion.set(null);
  }

  private onSuggestion(s: ClassificationSuggestion): void {
    this.classifying.set(false);
    this.suggestion.set(s);
  }

  private onSuggestionError(err: { error?: { detail?: string } }): void {
    this.classifying.set(false);
    this.snack.open(err?.error?.detail ?? 'Suggestion impossible', 'Fermer', { duration: 4000 });
  }

  save(): void {
    this.submitted.set(true);
    if (this.form.invalid || (this.isCreate && !this.file())) {
      return;
    }
    const v = this.form.getRawValue();
    const meta: DocumentMetadata = {
      title: v.title,
      categoryCode: v.categoryCode,
      description: v.description || null,
      tags: v.tags.split(',').map((t) => t.trim()).filter((t) => t.length > 0),
      aisType: v.aisType,
      reference: v.reference || null,
      effectiveDate: v.effectiveDate || null,
      expiryDate: v.expiryDate || null,
      revision: v.revision || null,
    };
    this.ref.close({ meta, file: this.file() });
  }
}
