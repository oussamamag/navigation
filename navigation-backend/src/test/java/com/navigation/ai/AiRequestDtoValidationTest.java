package com.navigation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Bean-validation constraints backing the {@code @Valid} gate on the new SPEC §8.8 request DTOs
 * (synthesis topic) — a blank or oversized topic is rejected as a 400 before any retrieval or
 * LLM call happens.
 */
class AiRequestDtoValidationTest {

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
  void blankTopicIsRejected() {
    var violations = validator.validate(new AiController.SynthesizeRequest("   "));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("topic"));
  }

  @Test
  void oversizedTopicIsRejected() {
    var violations = validator.validate(new AiController.SynthesizeRequest("x".repeat(201)));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("topic"));
  }

  @Test
  void validTopicPasses() {
    var violations = validator.validate(new AiController.SynthesizeRequest("NOTAM piste 1"));
    assertThat(violations).isEmpty();
  }

  @Test
  void askRequestBlankQuestionIsRejected() {
    var violations = validator.validate(new AiController.AskRequest(""));
    assertThat(violations).anyMatch(v -> v.getPropertyPath().toString().equals("question"));
  }
}
