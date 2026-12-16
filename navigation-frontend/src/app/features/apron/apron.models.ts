export type ApronCategory = 'MOVEMENT' | 'COORDINATION' | 'OBSERVATION' | 'INCIDENT' | 'OTHER';
export type ApronSeverity = 'INFO' | 'WARNING' | 'CRITICAL';

export const APRON_CATEGORIES: ApronCategory[] = [
  'MOVEMENT',
  'COORDINATION',
  'OBSERVATION',
  'INCIDENT',
  'OTHER',
];

/** Services an apron log entry can be routed to for coordination (SPEC §8.2) — a closed set of
 * the existing RBAC role codes (never invent a new one here; PISTE is excluded, it cannot route
 * to itself). */
export type CoordinationTarget = 'ATC' | 'AIS' | 'RH_FORMATION' | 'QUALITE' | 'SUPERVISEUR';

export const COORDINATION_TARGETS: CoordinationTarget[] = [
  'ATC',
  'AIS',
  'RH_FORMATION',
  'QUALITE',
  'SUPERVISEUR',
];

export type CoordinationStatus = 'ROUTED' | 'ACKNOWLEDGED' | 'RESOLVED' | 'REJECTED';

export interface ApronLogEntry {
  id: string;
  category: ApronCategory;
  severity: ApronSeverity;
  message: string;
  flightNumber: string | null;
  loggedBy: string | null;
  occurredAt: string;
  coordinationTarget: CoordinationTarget | null;
  coordinationStatus: CoordinationStatus | null;
  coordinationNote: string | null;
  coordinationRoutedBy: string | null;
  coordinationRoutedAt: string | null;
  coordinationResolutionNote: string | null;
  coordinationRespondedBy: string | null;
  coordinationRespondedAt: string | null;
}

export interface ApronLogPage {
  content: ApronLogEntry[];
  total: number;
  page: number;
  size: number;
}

export interface ApronLogPayload {
  category: ApronCategory;
  severity: ApronSeverity;
  message: string;
  flightNumber: string | null;
}

export interface RoutePayload {
  target: CoordinationTarget;
  note: string | null;
}
