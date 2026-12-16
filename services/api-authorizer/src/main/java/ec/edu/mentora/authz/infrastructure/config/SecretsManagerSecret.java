package ec.edu.mentora.authz.infrastructure.config;

import java.time.Duration;
import java.util.function.Supplier;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;

/** Reads the secret from AWS Secrets Manager with the role of the function. */
final class SecretsManagerSecret implements Supplier<String> {
  // Resilience (timeout): 1 s to connect, 1.5 s for each read, 2 s for each attempt and 3 s for the
  // whole call. The API Gateway waits 10 s for the authorizer.
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
  private static final Duration READ_TIMEOUT = Duration.ofMillis(1500);
  private static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(2);
  private static final Duration CALL_TIMEOUT = Duration.ofSeconds(3);
  // Resilience (retry): the SDK already retries; this bounds it to 2 attempts.
  private static final int ATTEMPTS = 2;

  private final String arn;

  SecretsManagerSecret(String arn) {
    this.arn = arn;
  }

  @Override
  public String get() {
    if (arn.isBlank()) {
      throw new IllegalStateException("AUTHZ_SECRET_ARN is not set");
    }
    // Resilience (timeout): of the connection and of each read.
    var http =
        UrlConnectionHttpClient.builder()
            .connectionTimeout(CONNECT_TIMEOUT)
            .socketTimeout(READ_TIMEOUT);
    var limits =
        ClientOverrideConfiguration.builder()
            // Resilience (timeout): of each attempt and of the whole call.
            .apiCallAttemptTimeout(ATTEMPT_TIMEOUT)
            .apiCallTimeout(CALL_TIMEOUT)
            // Resilience (retry): the retry of the SDK, not a second one around it.
            .retryStrategy(retry -> retry.maxAttempts(ATTEMPTS))
            .build();
    try (var secrets =
        SecretsManagerClient.builder()
            .httpClientBuilder(http)
            .overrideConfiguration(limits)
            .build()) {
      return secrets.getSecretValue(request -> request.secretId(arn)).secretString();
    }
  }
}
