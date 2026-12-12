package ec.edu.mentora.authz.domain.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.authz.domain.decision.Reason;
import ec.edu.mentora.authz.domain.decision.RefusalException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TokenRulesTest {
  private static final Instant NOW = Instant.ofEpochSecond(1_800_000_000L);

  private final UUID subject = UUID.randomUUID();
  private final UUID institution = UUID.randomUUID();
  private final TrustedIssuer issuer = issuer("https://idn.example/oauth2/jwks", 300);
  private final Map<String, Object> claims = completeClaims();

  @Test
  void acceptsACompleteToken() {
    AccessToken token = accept();

    assertThat(token)
        .isEqualTo(
            new AccessToken(
                subject, institution, "session-1", "token-1", "key-1", NOW.getEpochSecond()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"aud", "iat", "exp", "jti", "sub", "sid", "roles", "azp", "idp", "tid"})
  void refusesATokenWithoutAClaim(String claim) {
    claims.remove(claim);

    refuses(Reason.INVALID_CLAIMS);
  }

  @Test
  void findsTheAudienceInAList() {
    claims.put("aud", List.of("other", "mentora-api"));

    assertThat(accept().subject()).isEqualTo(subject);
  }

  @Test
  void refusesAnotherAudience() {
    claims.put("aud", "account");

    refuses(Reason.INVALID_CLAIMS);
  }

  @ParameterizedTest
  @CsvSource({"-300, -60", "60, 360"})
  void toleratesAClockDifferenceOfAMinute(long issued, long expires) {
    period(issued, expires);

    assertThat(accept().subject()).isEqualTo(subject);
  }

  @ParameterizedTest
  @CsvSource({"-361, -61", "61, 100", "0, 301", "0, 0"})
  void refusesATokenOutsideItsValidity(long issued, long expires) {
    period(issued, expires);

    refuses(Reason.OUTSIDE_VALIDITY);
  }

  @Test
  void refusesATokenThatIsNotValidYet() {
    claims.put("nbf", NOW.getEpochSecond() + 61);

    refuses(Reason.OUTSIDE_VALIDITY);
  }

  @ParameterizedTest
  @CsvSource({
    "tid, 00000000-0000-4000-8000-00000000000A",
    "sub, someone",
    "sid, with spaces",
    "jti, ''",
    "roles, ADM"
  })
  void refusesAClaimWithAnotherForm(String claim, String value) {
    claims.put(claim, value);

    refuses(Reason.INVALID_CLAIMS);
  }

  @Test
  void readsOnlyABearerHeader() {
    assertThat(BearerToken.from("Bearer a.b.c")).isEqualTo("a.b.c");
    assertThatThrownBy(() -> BearerToken.from(null)).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> BearerToken.from("Basic abc")).isInstanceOf(RefusalException.class);
    assertThatThrownBy(() -> BearerToken.from("Bearer a b")).isInstanceOf(RefusalException.class);
  }

  @Test
  void trustsOnlyIssuersWithHttpsKeysAndShortTokens() {
    assertThatThrownBy(() -> issuer("http://idn.example/oauth2/jwks", 300))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> issuer("https://idn.example/oauth2/jwks", 301))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> issuer("https://idn.example/oauth2/jwks", 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static TrustedIssuer issuer(String keys, long lifetime) {
    return new TrustedIssuer(
        "https://idn.example", URI.create(keys), "mentora-api", Duration.ofSeconds(lifetime));
  }

  private Map<String, Object> completeClaims() {
    Map<String, Object> complete = new HashMap<>();
    complete.put("aud", "mentora-api");
    complete.put("iat", NOW.getEpochSecond());
    complete.put("exp", NOW.getEpochSecond() + 300);
    complete.put("jti", "token-1");
    complete.put("sub", subject.toString());
    complete.put("sid", "session-1");
    complete.put("roles", List.of("ADM"));
    complete.put("azp", "web");
    complete.put("idp", "local");
    complete.put("tid", institution.toString());
    return complete;
  }

  private void period(long issued, long expires) {
    claims.put("iat", NOW.getEpochSecond() + issued);
    claims.put("exp", NOW.getEpochSecond() + expires);
  }

  private AccessToken accept() {
    return TokenRules.accept(new SignedClaims(issuer, "key-1", claims), NOW);
  }

  private void refuses(Reason reason) {
    assertThatThrownBy(this::accept)
        .isInstanceOfSatisfying(
            RefusalException.class, refused -> assertThat(refused.reason()).isEqualTo(reason));
  }
}
