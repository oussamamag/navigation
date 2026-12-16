package com.navigation.sites.web;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints on {@link SiteRequest}. These back the {@code @Valid} gate on the
 * controller: a blank/oversized code or an out-of-range coordinate is rejected as a 400 before any
 * persistence happens (duplicate-code is a 409 enforced in the service layer).
 */
class SiteRequestValidationTest {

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

  private static SiteRequest valid() {
    return new SiteRequest("ALG", "Alger", "DAAG", "Alger", "Algerie", "Africa/Algiers",
        true, 36.69, 3.21);
  }

  @Test
  void validRequestPasses() {
    assertThat(validator.validate(valid())).isEmpty();
  }

  @Test
  void blankCodeIsRejected() {
    var v = validator.validate(new SiteRequest("  ", "Alger", null, null, null, null,
        true, null, null));
    assertThat(v).anyMatch(x -> x.getPropertyPath().toString().equals("code"));
  }

  @Test
  void oversizedCodeIsRejected() {
    var v = validator.validate(new SiteRequest("A".repeat(17), "Alger", null, null, null, null,
        true, null, null));
    assertThat(v).anyMatch(x -> x.getPropertyPath().toString().equals("code"));
  }

  @Test
  void blankNameIsRejected() {
    var v = validator.validate(new SiteRequest("ALG", "", null, null, null, null,
        true, null, null));
    assertThat(v).anyMatch(x -> x.getPropertyPath().toString().equals("name"));
  }

  @Test
  void latitudeOutOfRangeIsRejected() {
    var v = validator.validate(new SiteRequest("ALG", "Alger", null, null, null, null,
        true, 95.0, 0.0));
    assertThat(v).anyMatch(x -> x.getPropertyPath().toString().equals("latitude"));
  }

  @Test
  void longitudeOutOfRangeIsRejected() {
    var v = validator.validate(new SiteRequest("ALG", "Alger", null, null, null, null,
        true, 0.0, 200.0));
    assertThat(v).anyMatch(x -> x.getPropertyPath().toString().equals("longitude"));
  }

  @Test
  void nullOptionalFieldsAreAllowed() {
    assertThat(validator.validate(new SiteRequest("ALG", "Alger", null, null, null, null,
        false, null, null))).isEmpty();
  }
}
