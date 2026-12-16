package com.navigation.predictions.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.navigation.predictions.web.PredictionDtos.TrafficForecastRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints on the forecast request DTOs. These back the {@code @Valid} gate on
 * the controller: an out-of-range horizon/lookback is rejected as a 400 before any forecast runs.
 */
class PredictionDtoValidationTest {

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
  void horizonAboveMaxIsRejected() {
    var violations = validator.validate(new TrafficForecastRequest(999, 30, null, null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("horizonDays"));
  }

  @Test
  void lookbackBelowMinIsRejected() {
    var violations = validator.validate(new TrafficForecastRequest(7, 1, null, null));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("lookbackDays"));
  }

  @Test
  void nullValuesAreAllowedAndDefaultedServerSide() {
    // Nulls are valid at the DTO layer; the service applies configured defaults.
    assertThat(validator.validate(new TrafficForecastRequest(null, null, null, null))).isEmpty();
  }

  @Test
  void inRangeRequestPasses() {
    assertThat(validator.validate(new TrafficForecastRequest(7, 30, "AF", "ORY"))).isEmpty();
  }
}
