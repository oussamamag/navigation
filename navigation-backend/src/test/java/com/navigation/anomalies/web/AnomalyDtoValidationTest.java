package com.navigation.anomalies.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.anomalies.web.AnomalyDtos.DismissRequest;
import com.navigation.anomalies.web.AnomalyDtos.ReviewRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints on the review request DTOs. Backs the {@code @Valid} gate on the
 * controller: a dismissal MUST carry a justification comment (a human must state why a flagged
 * candidate is discarded — traceability), rejected as 400 before any state change.
 */
class AnomalyDtoValidationTest {

  private static ValidatorFactory factory;
  private static Validator validator;

  @BeforeAll
  static void init() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void close() {
    factory.close();
  }

  @Test
  void dismissWithBlankCommentIsRejected() {
    var violations = validator.validate(new DismissRequest("   "));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("comment"));
  }

  @Test
  void dismissWithNullCommentIsRejected() {
    var violations = validator.validate(new DismissRequest(null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("comment"));
  }

  @Test
  void dismissWithCommentPasses() {
    assertThat(validator.validate(new DismissRequest("faux positif — donnée corrigée"))).isEmpty();
  }

  @Test
  void confirmCommentIsOptional() {
    // Confirm accepts a null comment (the reviewer's agreement is the decision).
    assertThat(validator.validate(new ReviewRequest(null))).isEmpty();
  }

  @Test
  void oversizedCommentIsRejected() {
    String tooLong = "x".repeat(1001);
    assertThat(validator.validate(new ReviewRequest(tooLong)))
        .anyMatch(v -> v.getPropertyPath().toString().equals("comment"));
  }
}
