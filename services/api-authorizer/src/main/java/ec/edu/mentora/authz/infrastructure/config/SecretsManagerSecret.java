package ec.edu.mentora.authz.infrastructure.config;

import java.util.function.Supplier;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient;

/** Reads the secret from AWS Secrets Manager with the role of the function. */
final class SecretsManagerSecret implements Supplier<String> {
  private final String arn;

  SecretsManagerSecret(String arn) {
    this.arn = arn;
  }

  @Override
  public String get() {
    if (arn.isBlank()) {
      throw new IllegalStateException("AUTHZ_SECRET_ARN is not set");
    }
    try (var secrets =
        SecretsManagerClient.builder()
            .httpClientBuilder(UrlConnectionHttpClient.builder())
            .build()) {
      return secrets.getSecretValue(request -> request.secretId(arn)).secretString();
    }
  }
}
