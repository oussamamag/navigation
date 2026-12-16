export interface AdminUser {
  id: string;
  username: string;
  email: string;
  enabled: boolean;
  roles: string[];
}

export interface RoleInfo {
  code: string;
  name: string;
  permissions: string[];
}

export interface CreateUserPayload {
  username: string;
  email: string;
  password: string;
  roleCodes: string[];
  enabled: boolean;
}

export interface UpdateUserPayload {
  email: string;
  roleCodes: string[];
  enabled: boolean;
}
