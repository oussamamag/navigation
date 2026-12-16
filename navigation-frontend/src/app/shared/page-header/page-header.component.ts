import { Component, Input } from '@angular/core';

/**
 * Consistent page header: title + optional subtitle on the left, projected actions on the right.
 * Usage: <app-page-header title="…" subtitle="…"><button …>…</button></app-page-header>
 */
@Component({
  selector: 'app-page-header',
  standalone: true,
  template: `
    <header class="page-header">
      <div class="titles">
        <h1>{{ title }}</h1>
        @if (subtitle) {
          <p>{{ subtitle }}</p>
        }
      </div>
      <div class="actions">
        <ng-content></ng-content>
      </div>
    </header>
  `,
  styles: [
    `
      .page-header {
        display: flex;
        align-items: flex-start;
        justify-content: space-between;
        gap: 16px;
        margin-bottom: 20px;
      }
      h1 {
        margin: 0;
        font-size: 22px;
        font-weight: 600;
        color: var(--navigation-text);
        letter-spacing: -0.2px;
      }
      p {
        margin: 4px 0 0;
        font-size: 13px;
        color: var(--navigation-text-2);
      }
      .actions {
        display: flex;
        gap: 8px;
        flex-shrink: 0;
        flex-wrap: wrap;
      }
      @media (max-width: 600px) {
        .page-header {
          flex-direction: column;
          align-items: stretch;
        }
        .actions {
          justify-content: flex-start;
        }
        .actions ::ng-deep .mat-mdc-button-base {
          flex: 1 1 auto;
        }
      }
    `,
  ],
})
export class PageHeaderComponent {
  @Input({ required: true }) title = '';
  @Input() subtitle?: string;
}
