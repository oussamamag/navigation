export type AnomalyType =
  | 'OUTLIER_DELAY'
  | 'ARRIVAL_BEFORE_DEPARTURE'
  | 'ACTUAL_TIME_STATUS_MISMATCH'
  | 'MISSING_COMPLETION_DATA'
  | 'VOLUME_SPIKE';

export type AnomalySeverity = 'INFO' | 'WARNING';
export type AnomalyReviewStatus = 'NEW' | 'CONFIRMED' | 'DISMISSED';

export interface Anomaly {
  id: string;
  type: AnomalyType;
  severity: AnomalySeverity;
  title: string;
  detail: string;
  metric: string | null;
  sourceRef: string | null;
  detectedAt: string;
  reviewStatus: AnomalyReviewStatus;
  reviewedBy: string | null;
  reviewedAt: string | null;
  reviewComment: string | null;
}

/** Mandatory governance banner served with every page (SPEC §6.2). */
export interface ReviewNotice {
  advisory: boolean;
  humanReviewRequired: boolean;
  notice: string;
}

export interface AnomalyPage {
  content: Anomaly[];
  total: number;
  page: number;
  size: number;
  notice: ReviewNotice;
}
