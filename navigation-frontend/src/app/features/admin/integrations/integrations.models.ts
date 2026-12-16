/** Types for the Admin → Intégrations screen (Phase 3E: REST import/export + LDAP status). */

export type ImportOutcome = 'IMPORTED' | 'UPDATED' | 'SKIPPED' | 'FAILED';

export interface ImportRowResult {
  row: number;
  flightNumber: string | null;
  outcome: ImportOutcome;
  message: string;
}

export interface ImportReport {
  total: number;
  imported: number;
  updated: number;
  skipped: number;
  failed: number;
  results: ImportRowResult[];
}

/** Read-only LDAP/AD configuration summary — never carries the manager password. */
export interface LdapStatus {
  enabled: boolean;
  url: string | null;
  baseDn: string;
  userSearchBase: string;
  groupSearchBase: string;
  defaultRole: string | null;
  groupRoleMappings: Record<string, string>;
}

export interface ExportFilters {
  flightNumber?: string;
  status?: string;
  airlineCode?: string;
  from?: string;
  to?: string;
}
