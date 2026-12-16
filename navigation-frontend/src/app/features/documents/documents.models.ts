/** SPEC §8.6/§9.4 "historique des accès" — one row per download. */
export interface AccessLogEntry {
  versionNumber: number | null;
  username: string;
  action: string;
  occurredAt: string;
}

/** SPEC §8.8 "résumé automatique de documents" — governed the same way as the RAG chat (grounded, traceable). */
export interface DocumentSummary {
  conversationId: string;
  documentId: string;
  documentTitle: string;
  summary: string;
  truncated: boolean;
  provider: string;
  model: string;
  /** Figures of the summary not found in the document (to be checked). */
  unverified?: string[];
}

/** SPEC §16.1 — one key information found in the document, with the excerpt it comes from. */
export interface KeyInfoItem {
  category: string;
  value: string;
  excerpt: string;
}

/** SPEC §16.1 « extraction d'informations clés » — rule-based, so nothing can be invented. */
export interface DocumentKeyInfo {
  conversationId: string;
  documentId: string;
  documentTitle: string;
  version: number;
  items: KeyInfoItem[];
  method: string;
}

export type AisType =
  | 'AIP'
  | 'SUP'
  | 'AIC'
  | 'NOTE'
  | 'PROCEDURE'
  | 'CIRCULAR'
  | 'QUALITY'
  | 'OTHER';

export const AIS_TYPES: AisType[] = [
  'AIP',
  'SUP',
  'AIC',
  'NOTE',
  'PROCEDURE',
  'CIRCULAR',
  'QUALITY',
  'OTHER',
];

export type ValidationState =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'UNDER_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'PUBLISHED'
  | 'ARCHIVED';

export const VALIDATION_STATES: ValidationState[] = [
  'DRAFT',
  'SUBMITTED',
  'UNDER_REVIEW',
  'APPROVED',
  'REJECTED',
  'PUBLISHED',
  'ARCHIVED',
];

/** French labels for the validation-state badge / filter. */
export const VALIDATION_STATE_LABELS: Record<ValidationState, string> = {
  DRAFT: 'Brouillon',
  SUBMITTED: 'Soumis',
  UNDER_REVIEW: 'En revue',
  APPROVED: 'Approuvé',
  REJECTED: 'Rejeté',
  PUBLISHED: 'Publié',
  ARCHIVED: 'Archivé',
};

export type ValidationAction =
  | 'SUBMIT'
  | 'START_REVIEW'
  | 'APPROVE'
  | 'REJECT'
  | 'PUBLISH'
  | 'RETURN'
  | 'ARCHIVE';

/** SPEC §8.6 "recherche avancée" — optional full-text + date-range document search filters. */
export interface DocumentSearchFilters {
  query?: string;
  category?: string;
  aisType?: AisType | '';
  validationState?: ValidationState | '';
  includeArchived?: boolean;
  createdFrom?: string | null;
  createdTo?: string | null;
  publishedFrom?: string | null;
  publishedTo?: string | null;
}

export interface DocumentRow {
  id: string;
  title: string;
  description: string | null;
  categoryCode: string;
  categoryName: string;
  tags: string[];
  aisType: AisType;
  reference: string | null;
  effectiveDate: string | null;
  expiryDate: string | null;
  revision: string | null;
  validationState: ValidationState;
  versionCount: number;
  latestVersion: number | null;
  latestFileName: string | null;
  updatedAt: string;
}

export interface DocumentVersion {
  id: string;
  versionNumber: number;
  fileName: string;
  contentType: string | null;
  sizeBytes: number;
  uploadedBy: string;
  uploadedAt: string;
  note: string | null;
}

export interface DocumentDetail {
  id: string;
  title: string;
  description: string | null;
  categoryCode: string;
  categoryName: string;
  tags: string[];
  aisType: AisType;
  reference: string | null;
  effectiveDate: string | null;
  expiryDate: string | null;
  revision: string | null;
  validationState: ValidationState;
  createdBy: string;
  createdAt: string;
  versions: DocumentVersion[];
}

export interface DocumentCategory {
  code: string;
  name: string;
}

export interface DocumentMetadata {
  title: string;
  categoryCode: string;
  description: string | null;
  tags: string[];
  aisType: AisType;
  reference: string | null;
  effectiveDate: string | null;
  expiryDate: string | null;
  revision: string | null;
}

// --- AIS distribution & read receipts ---------------------------------------

export type DistributionTargetType = 'ROLE' | 'SERVICE' | 'USER';

export interface DistributeTarget {
  targetType: DistributionTargetType;
  targetRef: string;
}

export interface DistributeRequest {
  targets: DistributeTarget[];
  note: string | null;
}

export interface DistributionResponse {
  id: string;
  documentId: string;
  targetType: DistributionTargetType;
  targetRef: string;
  distributedBy: string;
  distributedAt: string;
  note: string | null;
}

export interface RecipientStatus {
  userLogin: string;
  read: boolean;
  readAt: string | null;
}

export interface ReceiptStatus {
  documentId: string;
  title: string;
  expectedCount: number;
  readCount: number;
  recipients: RecipientStatus[];
  distributions: DistributionResponse[];
  unresolvedServiceTargets: string[];
}

export interface InboxItem {
  documentId: string;
  title: string;
  categoryCode: string;
  aisType: AisType;
  reference: string | null;
  effectiveDate: string | null;
  expiryDate: string | null;
  revision: string | null;
  updatedAt: string;
  read: boolean;
  readAt: string | null;
}

// --- validation workflow ----------------------------------------------------

export interface ValidationStep {
  id: string;
  documentId: string;
  fromState: ValidationState;
  toState: ValidationState;
  action: ValidationAction;
  actor: string;
  decidedAt: string;
  comment: string | null;
}

export interface ValidationStateResponse {
  documentId: string;
  state: ValidationState;
  step: ValidationStep | null;
}

export interface DelegationRequest {
  delegateLogin: string;
  fromDate: string;
  toDate: string | null;
  note: string | null;
}

export interface DelegationResponse {
  id: string;
  documentId: string | null;
  delegator: string;
  delegate: string;
  fromDate: string;
  toDate: string | null;
  revokedAt: string | null;
  note: string | null;
  active: boolean;
}
