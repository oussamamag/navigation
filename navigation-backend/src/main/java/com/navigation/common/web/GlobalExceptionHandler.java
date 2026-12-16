package com.navigation.common.web;

import com.navigation.common.exception.BadRequestException;
import com.navigation.common.exception.ConflictException;
import com.navigation.common.exception.NotFoundException;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Translates exceptions into RFC-7807 {@link ProblemDetail} responses.
 * Modules throw domain exceptions; add handlers here rather than returning raw errors.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
    pd.setType(URI.create("urn:navigation:validation-error"));
    ex.getBindingResult().getFieldErrors()
        .forEach(fe -> pd.setProperty(fe.getField(), fe.getDefaultMessage()));
    return pd;
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ProblemDetail handleConstraint(ConstraintViolationException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    pd.setType(URI.create("urn:navigation:validation-error"));
    return pd;
  }

  /** Route inconnue : 404 (et non 500), sans révéler de détail interne. */
  @ExceptionHandler(NoResourceFoundException.class)
  public ProblemDetail handleNoResource(NoResourceFoundException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ressource introuvable");
    pd.setType(URI.create("urn:navigation:not-found"));
    return pd;
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Access denied");
    pd.setType(URI.create("urn:navigation:access-denied"));
    return pd;
  }

  /** Account temporarily locked after repeated failed logins (brute-force protection). */
  @ExceptionHandler(LockedException.class)
  public ProblemDetail handleLocked(LockedException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.LOCKED, ex.getMessage());
    pd.setType(URI.create("urn:navigation:account-locked"));
    return pd;
  }

  /** Bad credentials / disabled account — never echo which part failed. */
  @ExceptionHandler(AuthenticationException.class)
  public ProblemDetail handleAuthentication(AuthenticationException ex) {
    ProblemDetail pd =
        ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Invalid credentials");
    pd.setType(URI.create("urn:navigation:authentication-failed"));
    return pd;
  }

  /** Malformed or structurally-mismatched request body (bad JSON, array instead of object, etc.). */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ProblemDetail handleUnreadableBody(HttpMessageNotReadableException ex) {
    ProblemDetail pd =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Corps de requête illisible ou mal formé.");
    pd.setType(URI.create("urn:navigation:malformed-request"));
    return pd;
  }

  @ExceptionHandler(BadRequestException.class)
  public ProblemDetail handleBadRequest(BadRequestException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    pd.setType(URI.create("urn:navigation:bad-request"));
    return pd;
  }

  @ExceptionHandler(NotFoundException.class)
  public ProblemDetail handleNotFound(NotFoundException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    pd.setType(URI.create("urn:navigation:not-found"));
    return pd;
  }

  @ExceptionHandler(ConflictException.class)
  public ProblemDetail handleConflict(ConflictException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    pd.setType(URI.create("urn:navigation:conflict"));
    return pd;
  }

  /** Two users edited the same record at once (JPA @Version mismatch) — not a server failure. */
  @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
  public ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
        "Cet enregistrement a été modifié par quelqu'un d'autre entre-temps. Rechargez et réessayez.");
    pd.setType(URI.create("urn:navigation:concurrent-modification"));
    return pd;
  }

  /**
   * Catch-all for anything not mapped above (DB errors, upstream AI provider failures, etc.).
   * Without this, an unhandled exception escapes Spring MVC's resolution entirely and the
   * client ends up seeing a bare 401 instead of the real failure — indistinguishable from an
   * expired session, which used to force a spurious logout/redirect on transient errors.
   */
  @ExceptionHandler(Exception.class)
  public ProblemDetail handleUnexpected(Exception ex) {
    log.error("Unhandled exception", ex);
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(
        HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur inattendue est survenue. Réessayez.");
    pd.setType(URI.create("urn:navigation:internal-error"));
    return pd;
  }
}
