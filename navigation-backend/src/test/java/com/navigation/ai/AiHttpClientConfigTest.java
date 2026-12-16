package com.navigation.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

class AiHttpClientConfigTest {

  @Test
  void imposeLeClientJdkAvecLeDelaiDeLectureConfigure() {
    RestClient.Builder builder = RestClient.builder();

    new AiHttpClientConfig()
        .aiHttpTimeouts(Duration.ofSeconds(5), Duration.ofSeconds(180))
        .customize(builder);

    Object factory = ReflectionTestUtils.getField(builder, "requestFactory");
    assertThat(factory).isInstanceOf(JdkClientHttpRequestFactory.class);
    assertThat(ReflectionTestUtils.getField(factory, "readTimeout")).isEqualTo(Duration.ofSeconds(180));
  }
}
