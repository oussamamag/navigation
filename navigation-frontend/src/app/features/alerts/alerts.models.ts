export type AlertType =
  | 'CERT_EXPIRED'
  | 'CERT_EXPIRING'
  | 'FLIGHT_DELAYED'
  | 'FLIGHT_CANCELLED'
  | 'APRON_INCIDENT'
  | 'APRON_COORDINATION'
  | 'MEDICAL_VISIT_DUE'
  | 'DOCUMENT_RETENTION_DUE';

export type AlertSeverity = 'INFO' | 'WARNING' | 'CRITICAL';
export type AlertStatus = 'OPEN' | 'ACKNOWLEDGED';

export interface Alert {
  id: string;
  type: AlertType;
  severity: AlertSeverity;
  title: string;
  message: string;
  sourceRef: string | null;
  status: AlertStatus;
  acknowledgedBy: string | null;
  acknowledgedAt: string | null;
  createdAt: string;
}

export interface AlertPage {
  content: Alert[];
  total: number;
  page: number;
  size: number;
}
