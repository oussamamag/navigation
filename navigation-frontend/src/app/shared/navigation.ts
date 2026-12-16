/**
 * Main menu (SPEC §7). `ready:false` items are placeholders until their phase lands.
 * `perm` optionally hides an item unless the user holds that permission (cosmetic; the
 * backend is the real gate).
 */
export interface NavItem {
  label: string;
  icon: string;
  route: string;
  ready: boolean;
  perm?: string;
}

export const NAV_ITEMS: NavItem[] = [
  { label: 'Dashboard', icon: 'dashboard', route: '/dashboard', ready: true },
  { label: 'Exploitation', icon: 'flight', route: '/flights', ready: true, perm: 'FLIGHTS:READ' },
  { label: 'Bureau de Piste', icon: 'connecting_airports', route: '/apron', ready: true, perm: 'APRON:READ' },
  { label: 'Coordination interservices', icon: 'forward_to_inbox', route: '/apron/coordination', ready: true, perm: 'APRON:COORDINATE' },
  { label: 'AIS / Documentation', icon: 'description', route: '/ais', ready: true, perm: 'DOCUMENTS:READ' },
  { label: 'Mes documents AIS', icon: 'inbox', route: '/ais/inbox', ready: true, perm: 'DOCUMENTS:READ' },
  { label: 'Statistiques', icon: 'bar_chart', route: '/statistics', ready: true, perm: 'STATISTICS:READ' },
  { label: 'Supervision', icon: 'hub', route: '/supervision', ready: true, perm: 'SITES:READ' },
  { label: 'Prévisions', icon: 'insights', route: '/predictions', ready: true, perm: 'STATISTICS:READ' },
  { label: 'Anomalies', icon: 'troubleshoot', route: '/anomalies', ready: true, perm: 'ANOMALIES:READ' },
  { label: 'Agents', icon: 'badge', route: '/agents', ready: true, perm: 'AGENTS:READ' },
  { label: 'Certifications', icon: 'verified', route: '/certifications', ready: true, perm: 'AGENTS:READ' },
  { label: 'Chat', icon: 'chat', route: '/chat', ready: true },
  { label: 'Assistant IA', icon: 'smart_toy', route: '/ai-assistant', ready: true, perm: 'DOCUMENTS:READ' },
  { label: 'Administration', icon: 'admin_panel_settings', route: '/admin', ready: true, perm: 'USERS:READ' },
  { label: 'Intégrations', icon: 'sync_alt', route: '/admin/integrations', ready: true, perm: 'FLIGHTS:EXPORT' },
  { label: 'Sites', icon: 'location_city', route: '/admin/sites', ready: true, perm: 'SITES:CREATE' },
  { label: 'Référentiels & catégories', icon: 'category', route: '/admin/reference-data', ready: true, perm: 'ADMIN:READ' },
  { label: 'Configuration alertes & seuils', icon: 'tune', route: '/admin/settings', ready: true, perm: 'ADMIN:READ' },
  { label: 'Audit', icon: 'fact_check', route: '/audit', ready: true, perm: 'AUDIT:READ' },
  { label: 'Centre d’alertes', icon: 'notifications_active', route: '/alerts', ready: true, perm: 'ALERTS:READ' },
];
