import { CategoryCount } from '../statistics/statistics.models';

/** The site a summary is scoped to. Null on the response means "all stations". */
export interface SiteRef {
  id: string;
  code: string;
  name: string;
}

/**
 * Traffic KPIs + breakdowns. Always global — `siteScoped` is always false; flights are keyed off
 * airports, not the ANS station, so they are not site-attributable.
 */
export interface TrafficBlock {
  totalFlights: number;
  delayed: number;
  cancelled: number;
  onTime: number;
  delayRatePct: number;
  cancellationRatePct: number;
  onTimeRatePct: number;
  distinctAirlines: number;
  siteScoped: boolean;
  byStatus: CategoryCount[];
  byAircraftType: CategoryCount[];
  monthly: CategoryCount[];
  byHour: CategoryCount[];
}

/**
 * A row in the dashboard's "Notifications" feed. Mirrors backend
 * {@code DashboardDtos.NotificationItem} — sourced from recent open alerts
 * (`kind: 'ALERT'`) and certifications nearing expiry (`kind: 'CERTIFICATION_EXPIRY'`), newest
 * first. `severity` is the alert's severity or the certification's expiry status, depending on
 * `kind`. `route` is a frontend-relative path (e.g. `/alerts`, `/agents/{id}`) to link the row to.
 */
export interface NotificationItem {
  kind: 'ALERT' | 'CERTIFICATION_EXPIRY';
  id: string;
  title: string;
  detail: string;
  severity: string;
  occurredAt: string;
  route: string;
}

/**
 * Consolidated dashboard payload. Mirrors backend {@code DashboardDtos.DashboardSummary}. The
 * cross-module counts are null when the caller lacks the matching server-side permission
 * (documents -> DOCUMENTS:READ, openAlerts -> ALERTS:READ, openAnomalies -> ANOMALIES:READ,
 * agentsCount/certificationsExpiringSoon -> AGENTS:READ). `site` is set only when scoped.
 * `notifications` is an empty array (never null) when the caller holds neither ALERTS:READ nor
 * AGENTS:READ.
 */
export interface DashboardSummary {
  generatedAt: string;
  from: string | null;
  to: string | null;
  site: SiteRef | null;
  workforceSiteScoped: boolean;
  traffic: TrafficBlock;
  documentsCount: number | null;
  openAlerts: number | null;
  openAnomalies: number | null;
  agentsCount: number | null;
  certificationsExpiringSoon: number | null;
  expiryWindowDays: number;
  notifications: NotificationItem[];
}

/** Date-range presets offered by the dashboard toolbar. */
export type RangePreset = '7d' | '30d' | '90d' | 'ytd' | 'all';
