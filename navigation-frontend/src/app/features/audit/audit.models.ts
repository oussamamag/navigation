/** One changed field on an audit entry, e.g. ("email", "old@x.io", "new@x.io") — SPEC §9.4. */
export interface AuditChange {
  field: string;
  oldValue: string | null;
  newValue: string | null;
}

export interface AuditEntry {
  id: string;
  timestamp: string;
  actor: string;
  action: string;
  httpMethod: string | null;
  path: string | null;
  statusCode: number | null;
  ip: string | null;
  /** Before/after field diff (SPEC §9.4); empty for actions with no tracked diff. */
  changes: AuditChange[];
}

export interface AuditPage {
  content: AuditEntry[];
  total: number;
  page: number;
  size: number;
}
