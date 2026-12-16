package com.navigation.integrations.webhook;

import java.net.URI;
import java.time.Duration;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * JDK-backed {@link WebhookSender} with bounded connect/read timeouts, always active (the webhook
 * feature is gated by the admin-configurable {@code webhook_settings.enabled} row, not a static
 * property) — deliberately independent of the generic integrations-framework feature flag so this
 * capability does not depend on that optional framework being enabled.
 */
@Component
public class HttpWebhookSender implements WebhookSender {

  private static final String SIGNATURE_HEADER = "X-Navigation-Signature-256";

  private final RestClient client;

  public HttpWebhookSender() {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(5));
    factory.setReadTimeout(Duration.ofSeconds(10));
    this.client = RestClient.builder().requestFactory(factory).build();
  }

  @Override
  public int post(URI target, byte[] body, String signatureHeaderValue) {
    return client.post()
        .uri(target)
        .contentType(MediaType.APPLICATION_JSON)
        .headers(h -> {
          if (signatureHeaderValue != null) {
            h.set(SIGNATURE_HEADER, signatureHeaderValue);
          }
        })
        .body(body)
        .exchange((request, response) -> response.getStatusCode().value());
  }
}
