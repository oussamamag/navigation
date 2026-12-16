import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule } from '@angular/material/dialog';
import { MatIconModule } from '@angular/material/icon';
import { CertificationRenewal } from './agents.models';

export interface RenewalHistoryData {
  typeName: string;
  renewals: CertificationRenewal[];
}

/** Read-only "historique des renouvellements" list for a certification (SPEC §8.5). */
@Component({
  selector: 'app-renewal-history-dialog',
  standalone: true,
  imports: [DatePipe, MatDialogModule, MatButtonModule, MatIconModule],
  template: `
    <h2 mat-dialog-title>Historique des renouvellements — {{ data.typeName }}</h2>
    <mat-dialog-content>
      @if (data.renewals.length === 0) {
        <div class="empty"><mat-icon>history</mat-icon><p>Aucun renouvellement enregistré.</p></div>
      } @else {
        <ul class="list">
          @for (r of data.renewals; track r.id) {
            <li>
              <div class="when">{{ r.renewedAt | date: 'dd/MM/yyyy HH:mm' }} · {{ r.renewedBy || 'system' }}</div>
              <div class="change">
                <span class="label">Délivrance</span>
                <span>{{ r.previousIssueDate || '—' }} → {{ r.newIssueDate || '—' }}</span>
              </div>
              <div class="change">
                <span class="label">Expiration</span>
                <span>{{ r.previousExpiryDate || '—' }} → {{ r.newExpiryDate || '—' }}</span>
              </div>
            </li>
          }
        </ul>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Fermer</button>
    </mat-dialog-actions>
  `,
  styles: [
    `
      .list { list-style: none; margin: 0; padding: 0; min-width: 380px; display: flex; flex-direction: column; gap: 10px; }
      .list li { border-bottom: 1px solid var(--navigation-border); padding-bottom: 8px; }
      .when { font-size: 12px; color: var(--navigation-text-2); margin-bottom: 4px; }
      .change { display: flex; gap: 8px; font-size: 13px; }
      .change .label { color: var(--navigation-text-2); min-width: 80px; }
      .empty { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 24px 0; color: var(--navigation-text-2); }
    `,
  ],
})
export class RenewalHistoryDialogComponent {
  readonly data = inject<RenewalHistoryData>(MAT_DIALOG_DATA);
}
