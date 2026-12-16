import { Component, Input } from '@angular/core';
import { CategoryCount } from './statistics.models';

/** Vertical columns for a time series (hour-of-day, month). Single hue; value on hover. */
@Component({
  selector: 'app-column-chart',
  standalone: true,
  template: `
    <div class="chart">
      @for (c of items; track c.label) {
        <div class="col" [title]="label + ' ' + c.label + ' : ' + c.count">
          @if (c.count > 0) { <span class="v">{{ c.count }}</span> }
          <span class="bar" [style.height.%]="pct(c.count)"></span>
          <span class="x">{{ c.label }}</span>
        </div>
      }
    </div>
  `,
  styles: [
    `
      .chart {
        display: flex;
        align-items: flex-end;
        gap: 4px;
        height: 180px;
        padding-top: 18px;
        min-width: 0; // never force the card wider than its container
        max-width: 100%;
      }
      .col {
        flex: 1 1 0;
        min-width: 0;
        display: flex;
        flex-direction: column;
        align-items: center;
        justify-content: flex-end;
        height: 100%;
      }
      .bar {
        width: 100%;
        max-width: 22px;
        min-height: 2px;
        background: var(--navigation-primary);
        border-radius: 4px 4px 0 0;
        transition: height 0.3s ease;
      }
      .v { font-size: 10px; font-weight: 700; color: var(--navigation-text-2); margin-bottom: 2px; }
      .x {
        margin-top: 6px; font-size: 10px; color: var(--navigation-text-3);
        white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%;
      }
      @media (max-width: 600px) {
        .chart { height: 150px; gap: 2px; }
      }
    `,
  ],
})
export class ColumnChartComponent {
  @Input() items: CategoryCount[] = [];
  @Input() label = '';

  pct(count: number): number {
    const max = Math.max(1, ...this.items.map((i) => i.count));
    return (count / max) * 100;
  }
}
