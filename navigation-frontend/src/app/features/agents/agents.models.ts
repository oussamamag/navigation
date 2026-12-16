export type ExpiryStatus = 'NONE' | 'VALID' | 'EXPIRING_SOON' | 'EXPIRED';

export interface AgentRow {
  id: string;
  matricule: string;
  firstName: string;
  lastName: string;
  jobFunction: string | null;
  grade: string | null;
  email: string | null;
  active: boolean;
  serviceCode: string | null;
  serviceName: string | null;
  certificationCount: number;
  expiringCount: number;
  expiredCount: number;
}

export interface Certification {
  id: string;
  typeCode: string;
  typeName: string;
  reference: string | null;
  issueDate: string | null;
  expiryDate: string | null;
  status: ExpiryStatus;
  notes: string | null;
  hasAttachment: boolean;
  attachmentFileName: string | null;
}

export type MedicalVisitResult = 'APTE' | 'APTE_AVEC_RESTRICTION' | 'INAPTE';

export interface MedicalVisit {
  id: string;
  visitDate: string;
  examiner: string | null;
  result: MedicalVisitResult;
  restrictions: string | null;
  nextDueDate: string | null;
}

export interface MedicalVisitPayload {
  visitDate: string;
  examiner: string | null;
  result: MedicalVisitResult;
  restrictions: string | null;
  nextDueDate: string | null;
}

export type TrainingOutcome = 'REUSSI' | 'ECHEC' | 'EN_COURS';

export interface Training {
  id: string;
  title: string;
  provider: string | null;
  completionDate: string;
  durationHours: number | null;
  outcome: TrainingOutcome;
  certificateReference: string | null;
}

export interface TrainingPayload {
  title: string;
  provider: string | null;
  completionDate: string;
  durationHours: number | null;
  outcome: TrainingOutcome;
  certificateReference: string | null;
}

export interface CertificationRenewal {
  id: string;
  previousIssueDate: string | null;
  previousExpiryDate: string | null;
  newIssueDate: string | null;
  newExpiryDate: string | null;
  renewedBy: string | null;
  renewedAt: string;
}

export interface AgentDetail {
  id: string;
  matricule: string;
  firstName: string;
  lastName: string;
  jobFunction: string | null;
  grade: string | null;
  email: string | null;
  active: boolean;
  serviceCode: string | null;
  serviceName: string | null;
  certifications: Certification[];
}

export interface ExpiringCertification {
  certificationId: string;
  agentId: string;
  matricule: string;
  agentName: string;
  typeCode: string;
  typeName: string;
  expiryDate: string;
  status: ExpiryStatus;
}

export interface AgentPayload {
  matricule: string;
  firstName: string;
  lastName: string;
  jobFunction: string | null;
  grade: string | null;
  email: string | null;
  active: boolean;
  serviceCode: string | null;
}

export interface CertificationPayload {
  typeCode: string;
  reference: string | null;
  issueDate: string | null;
  expiryDate: string | null;
  notes: string | null;
}

export interface ServiceInfo {
  code: string;
  name: string;
}

export interface CertTypeInfo {
  code: string;
  name: string;
  validityMonths: number | null;
}
