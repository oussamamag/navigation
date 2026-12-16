package com.navigation.security.rbac;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** Wires the custom {@link NavigationPermissionEvaluator} into {@code @PreAuthorize} expressions. */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

  @Bean
  public MethodSecurityExpressionHandler methodSecurityExpressionHandler(
      NavigationPermissionEvaluator evaluator) {
    DefaultMethodSecurityExpressionHandler handler = new DefaultMethodSecurityExpressionHandler();
    handler.setPermissionEvaluator(evaluator);
    return handler;
  }
}
