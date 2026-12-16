/** Mirrors com.navigation.admin.web.AdminDtos (backend). */

export interface AlertSettings {
  certificationsExpiryWarningDays: number;
  aisExpiryWarningDays: number;
  medicalVisitDueWarningDays: number;
  /** SPEC §8.6 "archivage" — days after which a PUBLISHED/REJECTED document is retention-eligible. */
  documentRetentionDays: number;
}

export interface AnomalySettings {
  lookbackDays: number;
  outlierSigma: number;
  minDelayMinutes: number;
}

/**
 * Outbound webhook (cahier des charges §9.5 "intégration possible avec systèmes tiers").
 * {@code secretConfigured} tells the UI a secret is set without ever exposing it.
 */
export interface WebhookSettings {
  enabled: boolean;
  targetUrl: string | null;
  secretConfigured: boolean;
}

/** {@code secret} is write-only and optional: blank/omitted keeps the previously stored one. */
export interface UpdateWebhookSettings {
  enabled: boolean;
  targetUrl: string | null;
  secret?: string | null;
}
