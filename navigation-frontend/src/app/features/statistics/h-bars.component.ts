import { Component, Input } from '@angular/core';

export interface BarItem {
  label: string;
  count: number;
  color?: string;
}

/**
 * Horizontal magnitude bars (single hue by default). Value is direct-labelled; labels/values wear
 * text tokens, the bar carries magnitude. Rounded data-end anchored to the baseline (dataviz).
 */
@Component({
  selector: 'app-h-bars',
  standalone: true,
  template: `
    @if (items.length === 0) {
      <p class="empty">Aucune donnée.</p>
    } @else {
      <div class="bars">
        @for (b of items; track b.label) {
          <div class="row" [title]="b.label + ' : ' + b.count">
            <span class="label">{{ b.label }}</span>
            <span class="track">
              <span class="fill" [style.width.%]="pct(b.count)"
                    [style.background]="b.color || 'var(--navigation-primary)'"></span>
            </span>
            <span class="value">{{ b.count }}</span>
          </div>
        }
      </div>
    }
  `,
  styles: [
    `
      .bars { display: flex; flex-direction: column; gap: 9px; min-width: 0; }
      .row { display: flex; align-items: center; gap: 10px; min-width: 0; }
      .label {
        width: 96px; flex-shrink: 0; font-size: 12.5px; font-weight: 600;
        color: var(--navigation-text); text-align: right;
        overflow: hidden; text-overflow: ellipsis; white-space: nowrap;
      }
      .track { flex: 1; min-width: 0; height: 14px; background: rgba(148, 160, 184, 0.14); border-radius: 7px; }
      .fill { display: block; height: 100%; border-radius: 7px; min-width: 3px; transition: width 0.3s ease; }
      .value { width: 34px; flex-shrink: 0; font-size: 12.5px; font-weight: 700; color: var(--navigation-text-2); text-align: right; }
      .empty { color: var(--navigation-text-3); font-size: 13px; margin: 6px 0; text-align: center; }
      @media (max-width: 600px) {
        // Give the magnitude bars more room by trimming the reserved label column.
        .label { width: 68px; font-size: 12px; }
        .row { gap: 8px; }
      }
    `,
  ],
})
export class HBarsComponent {
  @Input() items: BarItem[] = [];

  pct(count: number): number {
    const max = Math.max(1, ...this.items.map((i) => i.count));
    return (count / max) * 100;
  }
}
