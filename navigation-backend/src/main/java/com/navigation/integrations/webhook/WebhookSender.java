package com.navigation.integrations.webhook;

import java.net.URI;

/** Delivers a signed webhook payload to the admin-configured target URL. Abstracted for testability. */
public interface WebhookSender {

  /**
   * POSTs {@code body} to {@code target} as JSON, with the HMAC signature header when one is
   * supplied (no signature when no secret is configured — the admin screen warns about this).
   *
   * @return the remote HTTP status code (the caller decides what counts as "delivered")
   * @throws RuntimeException on transport failure (connect/read timeout, TLS error, DNS, ...)
   */
  int post(URI target, byte[] body, String signatureHeaderValue);
}
