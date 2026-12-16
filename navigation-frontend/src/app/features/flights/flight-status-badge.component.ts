import { Component, Input } from '@angular/core';
import { FlightStatus } from './flights.models';

/** Colored pill + French label for a flight status. */
@Component({
  selector: 'app-flight-status',
  standalone: true,
  template: `<span class="badge" [class]="cls"><span class="dot"></span>{{ label }}</span>`,
  styles: [
    `
      .badge {
        display: inline-flex;
        align-items: center;
        gap: 6px;
        font-size: 12px;
        font-weight: 600;
        border-radius: 999px;
        padding: 3px 10px;
        white-space: nowrap;
      }
      .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
      .sched { color: #5a6a83; background: rgba(90, 106, 131, 0.14); }
      .board { color: #2f6fed; background: rgba(47, 111, 237, 0.14); }
      .air { color: #6b46d6; background: rgba(107, 70, 214, 0.14); }
      .ok { color: var(--navigation-ok); background: var(--navigation-ok-soft); }
      .warn { color: #b26a00; background: rgba(224, 138, 30, 0.16); }
      .err { color: var(--navigation-danger); background: var(--navigation-danger-soft); }
    `,
  ],
})
export class FlightStatusBadgeComponent {
  @Input({ required: true }) status: FlightStatus = 'SCHEDULED';

  private static readonly MAP: Record<FlightStatus, { cls: string; label: string }> = {
    SCHEDULED: { cls: 'sched', label: 'Programmé' },
    BOARDING: { cls: 'board', label: 'Embarquement' },
    DEPARTED: { cls: 'air', label: 'Parti' },
    EN_ROUTE: { cls: 'air', label: 'En route' },
    LANDED: { cls: 'ok', label: 'Atterri' },
    DELAYED: { cls: 'warn', label: 'Retardé' },
    CANCELLED: { cls: 'err', label: 'Annulé' },
    DIVERTED: { cls: 'err', label: 'Dérouté' },
  };

  get cls(): string {
    return FlightStatusBadgeComponent.MAP[this.status].cls;
  }
  get label(): string {
    return FlightStatusBadgeComponent.MAP[this.status].label;
  }
}
