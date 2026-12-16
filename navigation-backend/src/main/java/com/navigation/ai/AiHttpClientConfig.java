package com.navigation.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

/**
 * Délais HTTP des appels au fournisseur LLM (Ollama, via le {@code RestClient.Builder} de Spring AI).
 *
 * <p>Le client MinIO apporte OkHttp sur le classpath ; Spring Boot 3.3 le choisit alors pour tous les
 * {@code RestClient}, avec son délai de lecture par défaut de 10 s. Sur le CPU du cluster, une réponse
 * RAG de qwen2.5 prend plus longtemps : toutes les fonctions IA échouaient en « timeout ». On impose
 * ici le client HTTP du JDK (HTTP/1.1) avec un délai de lecture configurable (180 s par défaut).
 *
 * <p>Le client des webhooks garde ses propres délais courts : il construit son {@code RestClient}
 * lui-même et n'est pas concerné par ce customizer.
 */
@Configuration
public class AiHttpClientConfig {

  @Bean
  RestClientCustomizer aiHttpTimeouts(
      @Value("${navigation.ai.http.connect-timeout:5s}") Duration connectTimeout,
      @Value("${navigation.ai.http.read-timeout:180s}") Duration readTimeout) {
    return builder -> {
      HttpClient http = HttpClient.newBuilder()
          .version(HttpClient.Version.HTTP_1_1)
          .connectTimeout(connectTimeout)
          .build();
      JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
      factory.setReadTimeout(readTimeout);
      builder.requestFactory(factory);
    };
  }
}
