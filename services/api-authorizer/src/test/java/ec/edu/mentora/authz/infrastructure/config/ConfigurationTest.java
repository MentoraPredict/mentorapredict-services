package ec.edu.mentora.authz.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.authz.application.port.in.AuthorizeRequestUseCase;
import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.time.Duration;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigurationTest {
  private static final String ISSUERS =
      """
      {"https://idn.example": {"jwksUri": "https://idn.example/oauth2/jwks",
       "audience": "mentora-api", "maxLifetimeSeconds": 300}}
      """;

  @Test
  void readsTheTrustedIssuers() {
    assertThat(IssuerSettings.parse(ISSUERS))
        .singleElement()
        .satisfies(
            issuer -> {
              assertThat(issuer.issuer()).isEqualTo("https://idn.example");
              assertThat(issuer.audience()).isEqualTo("mentora-api");
              assertThat(issuer.maxLifetime()).isEqualTo(Duration.ofMinutes(5));
            });
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{}", "[]", "{\"https://idn.example\": {}}"})
  void doesNotStartWithoutCompleteIssuers(String document) {
    assertThatThrownBy(() -> IssuerSettings.parse(document))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void readsTheSecretOnce() {
    var reads = new AtomicInteger();
    var secret =
        new AuthorizerSecret(
            () -> {
              reads.incrementAndGet();
              return "{\"valkeyUrl\": \"redis://localhost\", \"usageKey\": \"plan-key\"}";
            });

    assertThat(secret.usageKey()).contains("plan-key");
    assertThat(secret.valkeyUrl()).isEqualTo("redis://localhost");
    assertThat(reads).hasValue(1);
  }

  @Test
  void readsAnIncompleteSecretAgain() {
    var reads = new AtomicInteger();
    var secret =
        new AuthorizerSecret(
            () -> reads.incrementAndGet() == 1 ? "{}" : "{\"usageKey\": \"plan-key\"}");

    assertThat(secret.usageKey()).isEmpty();
    assertThat(secret.usageKey()).contains("plan-key");
  }

  @Test
  void isNotConfiguredWithoutAReadableSecret() {
    var unreadable = new AuthorizerSecret(() -> "plan-key");
    var absent = new AuthorizerSecret(new SecretsManagerSecret(""));

    assertThatThrownBy(unreadable::usageKey).isInstanceOf(RefusalException.class);
    assertThatThrownBy(absent::valkeyUrl).isInstanceOf(RefusalException.class);
  }

  @Test
  void packagesTheAuthorizerForTheEntryPoint() {
    assertThat(ServiceLoader.load(AuthorizeRequestUseCase.class).stream())
        .anyMatch(provider -> provider.type() == EnvironmentAuthorizer.class);
  }

  @Test
  void wiresTheAuthorizerFromTheEnvironment() {
    var authorizer =
        new EnvironmentAuthorizer(Map.of("AUTHZ_TRUSTED_ISSUERS", ISSUERS), () -> "{}");

    assertThat(authorizer.authorize(null))
        .isEqualTo(Decision.refused(Reason.NO_BEARER_TOKEN, null));
  }
}
