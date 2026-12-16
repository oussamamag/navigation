package com.navigation.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerNotFoundTest {

  @Test
  void anUnknownRouteIsAnswered404NotAServerError() {
    GlobalExceptionHandler handler = new GlobalExceptionHandler();

    ProblemDetail pd = handler.handleNoResource(new NoResourceFoundException(HttpMethod.GET, "api/v1/inexistant"));

    assertThat(pd.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    assertThat(pd.getType().toString()).isEqualTo("urn:navigation:not-found");
    assertThat(pd.getDetail()).doesNotContain("api/v1");
  }
}
