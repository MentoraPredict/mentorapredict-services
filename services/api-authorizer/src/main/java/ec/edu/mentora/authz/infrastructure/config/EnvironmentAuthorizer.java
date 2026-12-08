package ec.edu.mentora.authz.infrastructure.config;

import ec.edu.mentora.authz.application.AuthenticateToken;
import ec.edu.mentora.authz.application.AuthorizeRequest;
import ec.edu.mentora.authz.application.port.in.AuthorizeRequestUseCase;
import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.infrastructure.keys.NimbusTokenSignature;
import ec.edu.mentora.authz.infrastructure.state.ValkeyStoredState;
import java.time.Clock;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The authorizer wired from the environment of the function. The entry point finds it through the
 * service loader, so it does not depend on the adapters.
 */
// The composition root names every adapter.
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
public final class EnvironmentAuthorizer implements AuthorizeRequestUseCase {
  private final AuthorizeRequestUseCase authorizer;

  public EnvironmentAuthorizer() {
    this(
        System.getenv(),
        new SecretsManagerSecret(System.getenv().getOrDefault("AUTHZ_SECRET_ARN", "")));
  }

  EnvironmentAuthorizer(Map<String, String> environment, Supplier<String> secretDocument) {
    var clock = Clock.systemUTC();
    var secret = new AuthorizerSecret(secretDocument);
    var issuers = IssuerSettings.parse(environment.get("AUTHZ_TRUSTED_ISSUERS"));
    var signatures = NimbusTokenSignature.overHttps(issuers, clock);
    this.authorizer =
        new AuthorizeRequest(
            new AuthenticateToken(signatures, clock),
            new ValkeyStoredState(secret::valkeyUrl),
            secret);
  }

  @Override
  public Decision authorize(@Nullable String authorizationHeader) {
    return authorizer.authorize(authorizationHeader);
  }
}
