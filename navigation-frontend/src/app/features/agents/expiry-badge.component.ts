import { Component, Input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { ExpiryStatus } from './agents.models';

/** Status pill for a certification's expiry — icon + label, never colour-alone. */
@Component({
  selector: 'app-expiry-badge',
  standalone: true,
  imports: [MatIconModule],
  template: `<span class="badge" [class]="cls"><mat-icon>{{ icon }}</mat-icon>{{ text }}</span>`,
  styles: [
    `
      .badge {
        display: inline-flex;
        align-items: center;
        gap: 4px;
        font-size: 11px;
        font-weight: 600;
        border-radius: 999px;
        padding: 3px 10px;
        white-space: nowrap;
      }
      .badge mat-icon {
        font-size: 14px;
        width: 14px;
        height: 14px;
        line-height: 14px;
      }
      .valid { color: var(--navigation-ok); background: var(--navigation-ok-soft); }
      .soon { color: var(--navigation-warn); background: var(--navigation-warn-soft); }
      .expired { color: var(--navigation-danger); background: var(--navigation-danger-soft); }
      .none { color: var(--navigation-text-3); background: rgba(148, 160, 184, 0.14); }
    `,
  ],
})
export class ExpiryBadgeComponent {
  @Input({ required: true }) status: ExpiryStatus = 'NONE';

  get cls(): string {
    return {
      VALID: 'valid',
      EXPIRING_SOON: 'soon',
      EXPIRED: 'expired',
      NONE: 'none',
    }[this.status];
  }

  get icon(): string {
    return {
      VALID: 'check_circle',
      EXPIRING_SOON: 'schedule',
      EXPIRED: 'error',
      NONE: 'remove',
    }[this.status];
  }

  get text(): string {
    return {
      VALID: 'Valide',
      EXPIRING_SOON: 'À échéance',
      EXPIRED: 'Expiré',
      NONE: '—',
    }[this.status];
  }
}
