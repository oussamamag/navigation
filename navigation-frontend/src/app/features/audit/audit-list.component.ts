import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { Subject, debounceTime } from 'rxjs';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { AuditEntry } from './audit.models';
import { AuditService } from './audit.service';

@Component({
  selector: 'app-audit-list',
  standalone: true,
  imports: [
    DatePipe,
    FormsModule,
    PageHeaderComponent,
    MatButtonModule,
    MatCardModule,
    MatTableModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatIconModule,
    MatProgressBarModule,
  ],
  templateUrl: './audit-list.component.html',
  styleUrl: './audit-list.component.scss',
})
export class AuditListComponent implements OnInit {
  private readonly api = inject(AuditService);

  readonly entries = signal<AuditEntry[]>([]);
  readonly total = signal(0);
  readonly loading = signal(true);
  readonly columns = ['timestamp', 'actor', 'action', 'request', 'status', 'ip', 'expand'];
  readonly actions = ['LOGIN', 'CREATE', 'UPDATE', 'DELETE', 'ACTION'];

  /** Id of the entry whose before/after diff (SPEC §9.4) is currently expanded, if any. */
  readonly expandedId = signal<string | null>(null);

  actor = '';
  action = '';
  pageIndex = 0;
  pageSize = 25;

  private readonly actorInput$ = new Subject<void>();

  ngOnInit(): void {
    this.actorInput$.pipe(debounceTime(300)).subscribe(() => {
      this.pageIndex = 0;
      this.load();
    });
    this.load();
  }

  load(): void {
    this.loading.set(true);
    this.expandedId.set(null);
    this.api.search(this.actor.trim(), this.action, this.pageIndex, this.pageSize).subscribe({
      next: (p) => {
        this.entries.set(p.content);
        this.total.set(p.total);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  /** Toggles the before/after diff row (SPEC §9.4) for entries that have one. */
  toggleExpanded(entry: AuditEntry): void {
    if (!entry.changes?.length) return;
    this.expandedId.set(this.expandedId() === entry.id ? null : entry.id);
  }

  isExpanded(entry: AuditEntry): boolean {
    return this.expandedId() === entry.id;
  }

  onActor(): void {
    this.actorInput$.next();
  }

  onAction(): void {
    this.pageIndex = 0;
    this.load();
  }

  onPage(e: PageEvent): void {
    this.pageIndex = e.pageIndex;
    this.pageSize = e.pageSize;
    this.load();
  }

  statusClass(code: number | null): string {
    if (code == null) return '';
    if (code < 300) return 'ok';
    if (code < 500) return 'warn';
    return 'err';
  }
}
