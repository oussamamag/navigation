package com.navigation.common.exception;

/** Thrown on a business-rule conflict (duplicate, self-lockout, …) — mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

  public ConflictException(String message) {
    super(message);
  }
}
