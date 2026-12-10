package ec.edu.mentora.authz.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.authz.application.port.out.AuthorizerStatePort;
import ec.edu.mentora.authz.domain.decision.Decision;
import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import ec.edu.mentora.authz.domain.decision.StoredState;
import ec.edu.mentora.authz.domain.token.SignedClaims;
import ec.edu.mentora.authz.domain.token.TrustedIssuer;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorizeRequestTest {
  private static final Instant NOW = Instant.ofEpochSecond(1_800_000_000L);
  private static final String HEADER = "Bearer a.b.c";

  private final UUID institution = UUID.randomUUID();
  private final AuthorizerStatePort active =
      token -> new StoredState("1", institution.toString(), null, null, "ACTIVE");

  @Test
  void allowsAnAcceptedTokenWithTheUsageKey() {
    Decision decision = authorizer(active, Optional.of("plan-key")).authorize(HEADER);

    assertThat(decision)
        .isInstanceOfSatisfying(
            Decision.Allowed.class,
            allowed -> {
              assertThat(allowed.usageKey()).isEqualTo("plan-key");
              assertThat(allowed.token().institutionId()).isEqualTo(institution);
              assertThat(allowed.toString()).doesNotContain("plan-key");
            });
  }

  @Test
  void doesNotReadTheStateWithoutAToken() {
    AuthorizerStatePort untouched =
        token -> {
          throw new AssertionError("the state was read");
        };

    Decision decision = authorizer(untouched, Optional.of("plan-key")).authorize(null);

    assertThat(decision).isEqualTo(Decision.refused(Reason.NO_BEARER_TOKEN, null));
  }

  @Test
  void refusesWhenTheStateCannotBeRead() {
    AuthorizerStatePort down =
        token -> {
          throw new RefusalException(Reason.STATE_UNAVAILABLE);
        };

    assertThat(reasonOf(authorizer(down, Optional.of("plan-key")).authorize(HEADER)))
        .isEqualTo(Reason.STATE_UNAVAILABLE);
  }

  @Test
  void refusesWhatTheStateStops() {
    AuthorizerStatePort suspended =
        token -> new StoredState("1", institution.toString(), null, null, "SUSPENDED");

    assertThat(reasonOf(authorizer(suspended, Optional.of("plan-key")).authorize(HEADER)))
        .isEqualTo(Reason.INSTITUTION_NOT_ACTIVE);
  }

  @Test
  void refusesEverythingWithoutAUsageKey() {
    assertThat(reasonOf(authorizer(active, Optional.empty()).authorize(HEADER)))
        .isEqualTo(Reason.NOT_CONFIGURED);
  }

  private AuthorizeRequest authorizer(AuthorizerStatePort state, Optional<String> usageKey) {
    var authentication = new AuthenticateToken(token -> claims(), Clock.fixed(NOW, ZoneOffset.UTC));
    return new AuthorizeRequest(authentication, state, () -> usageKey);
  }

  private SignedClaims claims() {
    var issuer =
        new TrustedIssuer(
            "https://idn.example",
            URI.create("https://idn.example/oauth2/jwks"),
            "mentora-api",
            Duration.ofMinutes(5));
    Map<String, Object> claims =
        Map.of(
            "aud",
            "mentora-api",
            "iat",
            NOW.getEpochSecond(),
            "exp",
            NOW.getEpochSecond() + 300,
            "jti",
            "token",
            "sub",
            UUID.randomUUID().toString(),
            "sid",
            "session",
            "roles",
            List.of(),
            "azp",
            "web",
            "idp",
            "local",
            "tid",
            institution.toString());
    return new SignedClaims(issuer, "key", claims);
  }

  private static Reason reasonOf(Decision decision) {
    return ((Decision.Refused) decision).reason();
  }
}
