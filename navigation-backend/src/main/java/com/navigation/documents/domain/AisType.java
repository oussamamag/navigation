package com.navigation.documents.domain;

/**
 * First-class AIS typing for a {@link Document} (SPEC §3.5). AIP / SUP / AIC are the aeronautical
 * information publications; the remaining values type internal documentation. Non-AIS documents
 * default to {@link #OTHER}.
 */
public enum AisType {
  AIP,
  SUP,
  AIC,
  NOTE,
  PROCEDURE,
  CIRCULAR,
  QUALITY,
  OTHER
}
