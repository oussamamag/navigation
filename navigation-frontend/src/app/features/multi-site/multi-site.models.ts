/** A physical site of the ANS provider (HQ, control centre, station). Mirrors backend SiteResponse. */
export interface Site {
  id: string;
  code: string;
  name: string;
  icaoCode: string | null;
  city: string | null;
  country: string | null;
  timezone: string;
  active: boolean;
  latitude: number | null;
  longitude: number | null;
  servicesCount: number;
}

/** Create / update payload. Mirrors backend SiteRequest. */
export interface SitePayload {
  code: string;
  name: string;
  icaoCode: string | null;
  city: string | null;
  country: string | null;
  timezone: string;
  active: boolean;
  latitude: number | null;
  longitude: number | null;
}

/**
 * One supervision roll-up row. `siteId`/`code` are null for the synthetic "unassigned" bucket and
 * for the totals row (which carries code = "TOTAL").
 */
export interface SupervisionRow {
  siteId: string | null;
  code: string | null;
  name: string;
  active: boolean;
  servicesCount: number;
  agentsCount: number;
  staffActive: number;
  certificationsExpiringSoon: number;
}

/** Full supervision snapshot. Mirrors backend SupervisionReport. */
export interface SupervisionReport {
  rows: SupervisionRow[];
  totals: SupervisionRow;
  expiryWindowDays: number;
  generatedAt: string;
}
