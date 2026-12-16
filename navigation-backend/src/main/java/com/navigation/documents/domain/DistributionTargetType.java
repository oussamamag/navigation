package com.navigation.documents.domain;

/** Kind of recipient a document can be distributed to (SPEC §3.5 targeted distribution). */
public enum DistributionTargetType {
  /** A role code, e.g. {@code ATC}. */
  ROLE,
  /** An organisational service code. */
  SERVICE,
  /** A single user login. */
  USER
}
