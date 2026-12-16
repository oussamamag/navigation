import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { permissionGuard } from './core/guards/permission.guard';
import { MainLayoutComponent } from './shared/layout/main-layout.component';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () =>
      import('./features/auth/login/login.component').then((m) => m.LoginComponent),
  },
  {
    path: '',
    component: MainLayoutComponent,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
      {
        path: 'dashboard',
        loadComponent: () =>
          import('./features/dashboard/dashboard.component').then((m) => m.DashboardComponent),
      },
      // Placeholder routes for modules delivered in later phases (see docs/PLANNING.md).
      {
        path: 'flights',
        loadComponent: () =>
          import('./features/flights/flight-list.component').then((m) => m.FlightListComponent),
      },
      {
        path: 'flights/:id',
        loadComponent: () =>
          import('./features/flights/flight-detail.component').then((m) => m.FlightDetailComponent),
      },
      {
        path: 'apron',
        loadComponent: () =>
          import('./features/apron/bureau-piste.component').then((m) => m.BureauPisteComponent),
      },
      {
        path: 'apron/coordination',
        canActivate: [permissionGuard('APRON:COORDINATE')],
        loadComponent: () =>
          import('./features/apron/coordination-inbox.component').then(
            (m) => m.CoordinationInboxComponent,
          ),
      },
      {
        path: 'ais',
        loadComponent: () =>
          import('./features/documents/document-library.component').then(
            (m) => m.DocumentLibraryComponent,
          ),
      },
      {
        path: 'ais/inbox',
        loadComponent: () =>
          import('./features/documents/ais-inbox.component').then((m) => m.AisInboxComponent),
      },
      {
        path: 'ais/:id',
        loadComponent: () =>
          import('./features/documents/document-detail.component').then(
            (m) => m.DocumentDetailComponent,
          ),
      },
      {
        path: 'statistics',
        loadComponent: () =>
          import('./features/statistics/statistics.component').then((m) => m.StatisticsComponent),
      },
      {
        path: 'supervision',
        canActivate: [permissionGuard('SITES:READ')],
        loadComponent: () =>
          import('./features/multi-site/supervision.component').then(
            (m) => m.SupervisionComponent,
          ),
      },
      {
        path: 'predictions',
        canActivate: [permissionGuard('STATISTICS:READ')],
        loadComponent: () =>
          import('./features/predictions/predictions.component').then(
            (m) => m.PredictionsComponent,
          ),
      },
      {
        path: 'agents',
        loadComponent: () =>
          import('./features/agents/agent-list.component').then((m) => m.AgentListComponent),
      },
      {
        path: 'agents/:id',
        loadComponent: () =>
          import('./features/agents/agent-detail.component').then((m) => m.AgentDetailComponent),
      },
      {
        path: 'certifications',
        loadComponent: () =>
          import('./features/agents/certifications-overview.component').then(
            (m) => m.CertificationsOverviewComponent,
          ),
      },
      {
        path: 'chat',
        loadComponent: () =>
          import('./features/chat/chat.component').then((m) => m.ChatComponent),
      },
      {
        path: 'ai-assistant',
        loadComponent: () =>
          import('./features/ai-assistant/ai-assistant.component').then(
            (m) => m.AiAssistantComponent,
          ),
      },
      {
        path: 'admin',
        loadComponent: () =>
          import('./features/admin/users/user-list.component').then((m) => m.UserListComponent),
      },
      {
        path: 'admin/integrations',
        canActivate: [permissionGuard('FLIGHTS:EXPORT')],
        loadComponent: () =>
          import('./features/admin/integrations/integrations.component').then(
            (m) => m.IntegrationsComponent,
          ),
      },
      {
        path: 'admin/sites',
        canActivate: [permissionGuard('SITES:CREATE')],
        loadComponent: () =>
          import('./features/multi-site/site-list.component').then((m) => m.SiteListComponent),
      },
      {
        path: 'admin/reference-data',
        canActivate: [permissionGuard('ADMIN:READ')],
        loadComponent: () =>
          import('./features/admin/reference-data/reference-data.component').then(
            (m) => m.ReferenceDataComponent,
          ),
      },
      {
        path: 'admin/settings',
        canActivate: [permissionGuard('ADMIN:READ')],
        loadComponent: () =>
          import('./features/admin/settings/settings.component').then(
            (m) => m.AdminSettingsComponent,
          ),
      },
      {
        path: 'audit',
        canActivate: [permissionGuard('AUDIT:READ')],
        loadComponent: () =>
          import('./features/audit/audit-list.component').then((m) => m.AuditListComponent),
      },
      {
        path: 'alerts',
        loadComponent: () =>
          import('./features/alerts/alert-center.component').then((m) => m.AlertCenterComponent),
      },
      {
        path: 'anomalies',
        canActivate: [permissionGuard('ANOMALIES:READ')],
        loadComponent: () =>
          import('./features/anomalies/anomaly-review.component').then(
            (m) => m.AnomalyReviewComponent,
          ),
      },
      {
        // Self-service MFA + session management (SPEC §9.1) — no permission guard: every
        // authenticated user manages their own account here, same as "Changer mon mot de passe".
        path: 'account/security',
        loadComponent: () =>
          import('./features/account/security/account-security.component').then(
            (m) => m.AccountSecurityComponent,
          ),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
