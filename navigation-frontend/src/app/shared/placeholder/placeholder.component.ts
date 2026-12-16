import { Component } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';

/** Generic "coming soon" page for routes whose module is not built yet. */
@Component({
  selector: 'app-placeholder',
  standalone: true,
  imports: [MatCardModule, MatIconModule],
  template: `
    <mat-card class="ph">
      <mat-icon>construction</mat-icon>
      <h2>Module à venir</h2>
      <p>Cette section sera livrée dans une phase ultérieure (voir docs/PLANNING.md).</p>
    </mat-card>
  `,
  styles: [
    `
      .ph {
        max-width: 480px;
        margin: 40px auto;
        padding: 32px;
        text-align: center;
        color: #62708a;
      }
      mat-icon {
        font-size: 40px;
        width: 40px;
        height: 40px;
        color: #94a0b8;
      }
      h2 {
        color: #1b2a41;
        margin: 12px 0 8px;
      }
    `,
  ],
})
export class PlaceholderComponent {}
