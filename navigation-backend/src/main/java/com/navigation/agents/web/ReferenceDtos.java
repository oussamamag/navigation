package com.navigation.agents.web;

/** Small read-only reference DTOs used to populate pickers. */
public final class ReferenceDtos {

  private ReferenceDtos() {}

  public record ServiceResponse(String code, String name) {}

  public record CertificationTypeResponse(String code, String name, Integer validityMonths) {}
}
