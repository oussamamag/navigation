import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { InboxItem } from './documents.models';
import { DocumentsService } from './documents.service';

/** "My AIS inbox": documents distributed to the current user, with mark-as-read (SPEC §3.5). */
@Component({
  selector: 'app-ais-inbox',
  standalone: true,
  imports: [
    DatePipe,
    PageHeaderComponent,
    MatCardModule,
    MatTableModule,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatSnackBarModule,
  ],
  templateUrl: './ais-inbox.component.html',
  styleUrl: './ais-inbox.component.scss',
})
export class AisInboxComponent implements OnInit {
  private readonly api = inject(DocumentsService);
  private readonly snack = inject(MatSnackBar);
  private readonly router = inject(Router);

  readonly items = signal<InboxItem[]>([]);
  readonly loading = signal(true);
  readonly unreadCount = computed(() => this.items().filter((i) => !i.read).length);
  readonly columns = ['title', 'aisType', 'reference', 'effective', 'expiry', 'status', 'actions'];

  ngOnInit(): void {
    this.reload();
  }

  reload(): void {
    this.loading.set(true);
    this.api.inbox().subscribe({
      next: (items) => {
        this.items.set(items);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  open(item: InboxItem): void {
    this.router.navigate(['/ais', item.documentId]);
  }

  markRead(item: InboxItem, event: Event): void {
    event.stopPropagation();
    this.api.markRead(item.documentId).subscribe({
      next: (updated) => {
        this.items.update((list) =>
          list.map((i) => (i.documentId === updated.documentId ? updated : i)),
        );
        this.snack.open('Marqué comme lu', 'OK', { duration: 2000 });
      },
      error: (e) =>
        this.snack.open(e?.error?.detail ?? 'Action impossible', 'Fermer', { duration: 5000 }),
    });
  }
}
