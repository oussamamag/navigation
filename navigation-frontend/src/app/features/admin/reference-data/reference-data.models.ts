/** Mirrors com.navigation.admin.web.AdminDtos (backend). */

export interface CategoryEntry {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

export interface CreateCategoryPayload {
  code: string;
  name: string;
}

export interface UpdateCategoryPayload {
  name: string;
}

export interface CertificationTypeEntry {
  id: string;
  code: string;
  name: string;
  validityMonths: number | null;
  active: boolean;
}

export interface CreateCertificationTypePayload {
  code: string;
  name: string;
  validityMonths: number | null;
}

export interface UpdateCertificationTypePayload {
  name: string;
  validityMonths: number | null;
}
