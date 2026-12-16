import { AfterViewInit, Component, OnInit, ViewChild, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatDialog, MatDialogModule } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSnackBar, MatSnackBarModule } from '@angular/material/snack-bar';
import { MatSort, MatSortModule } from '@angular/material/sort';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { PageHeaderComponent } from '../../shared/page-header/page-header.component';
import { AgentFormDialogComponent, AgentFormData } from './agent-form-dialog.component';
import { AgentRow, ServiceInfo } from './agents.models';
import { AgentsService } from './agents.service';

@Component({
  selector: 'app-agent-list',
  standalone: true,
  imports: [
    PageHeaderComponent,
    MatCardModule,
    MatTableModule,
    MatSortModule,
    MatPaginatorModule,
    MatFormFieldModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatTooltipModule,
    MatProgressBarModule,
    MatDialogModule,
    MatSnackBarModule,
  ],
  templateUrl: './agent-list.component.html',
  styleUrl: './agent-list.component.scss',
})
export class AgentListComponent implements OnInit, AfterViewInit {
  private readonly api = inject(AgentsService);
  private readonly dialog = inject(MatDialog);
  private readonly snack = inject(MatSnackBar);
  private readonly router = inject(Router);
  private readonly auth = inject(AuthService);

  readonly dataSource = new MatTableDataSource<AgentRow>([]);
  readonly loading = signal(true);
  readonly total = signal(0);
  readonly columns = ['matricule', 'name', 'jobFunction', 'grade', 'service', 'health', 'active'];
  readonly canCreate = this.auth.hasPermission('AGENTS:CREATE');

  private services: ServiceInfo[] = [];

  @ViewChild(MatSort) sort!: MatSort;
  @ViewChild(MatPaginator) paginator!: MatPaginator;

  ngOnInit(): void {
    this.api.listServices().subscribe({ next: (s) => (this.services = s) });
    this.reload();
  }

  ngAfterViewInit(): void {
    this.dataSource.sort = this.sort;
    this.dataSource.paginator = this.paginator;
    this.dataSource.filterPredicate = (a, f) =>
      `${a.matricule} ${a.firstName} ${a.lastName} ${a.jobFunction ?? ''} ${a.grade ?? ''} ${a.serviceName ?? ''}`
        .toLowerCase()
        .includes(f);
    this.dataSource.sortingDataAccessor = (a, prop) => {
      if (prop === 'name') return `${a.lastName} ${a.firstName}`.toLowerCase();
      if (prop === 'active') return String(a.active);
      if (prop === 'health') return a.expiredCount * 100 + a.expiringCount;
      return String((a as unknown as Record<string, unknown>)[prop] ?? '');
    };
  }

  reload(): void {
    this.loading.set(true);
    this.api.listAgents().subscribe({
      next: (a) => {
        this.dataSource.data = a;
        this.total.set(a.length);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  applyFilter(value: string): void {
    this.dataSource.filter = value.trim().toLowerCase();
  }

  open(agent: AgentRow): void {
    this.router.navigate(['/agents', agent.id]);
  }

  create(): void {
    const data: AgentFormData = { mode: 'create', services: this.services };
    this.dialog.open(AgentFormDialogComponent, { data }).afterClosed().subscribe((payload) => {
      if (payload) {
        this.api.createAgent(payload).subscribe({
          next: (a) => {
            this.snack.open('Agent créé', 'OK', { duration: 2500 });
            this.router.navigate(['/agents', a.id]);
          },
          error: (e) => this.snack.open(e?.error?.detail ?? 'Création impossible', 'Fermer', { duration: 5000 }),
        });
      }
    });
  }
}
