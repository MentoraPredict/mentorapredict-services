package ec.edu.mentora.platform.authorization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CheckedTokenTest {
  private static final Instant NOW = Instant.ofEpochSecond(1_800_000_000L);
  private static final String TENANT = "7c9e6679-7425-40de-944b-e07fc1f90ae7";
  private static final String HEADER = "{\"alg\":\"RS256\",\"kid\":\"k1\"}";

  private static Map<String, Object> claims() {
    Map<String, Object> claims = new LinkedHashMap<>();
    claims.put("sub", "0b7f6d3e-6a43-4f4b-8d8a-6f1c0e6d9a11");
    claims.put("tid", TENANT);
    claims.put("sid", "session-1");
    claims.put("jti", "token-1");
    claims.put("azp", "web");
    claims.put("idp", "local");
    claims.put("roles", List.of("ADM"));
    claims.put("aud", List.of("mentora-api"));
    claims.put("iat", NOW.getEpochSecond());
    claims.put("exp", NOW.getEpochSecond() + 300);
    return claims;
  }

  private static CheckedToken check(String header, Map<String, Object> claims) {
    String body =
        claims.entrySet().stream()
            .map(entry -> "\"" + entry.getKey() + "\":" + json(entry.getValue()))
            .collect(Collectors.joining(",", "{", "}"));
    String token = encoded(header) + "." + encoded(body) + ".c2ln";
    return CheckedToken.of(token, "mentora-api", Duration.ofMinutes(5), NOW);
  }

  private static String json(Object value) {
    if (value instanceof List<?> items) {
      return items.stream().map(CheckedTokenTest::json).collect(Collectors.joining(",", "[", "]"));
    }
    return value instanceof String ? "\"" + value + "\"" : String.valueOf(value);
  }

  private static String encoded(String json) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }

  private static @Nullable TokenRefusal refusalOf(String header, Map<String, Object> claims) {
    try {
      check(header, claims);
      return null;
    } catch (RefusedTokenException refused) {
      return refused.refusal();
    }
  }

  @Test
  void acceptsATokenWithEveryClaim() {
    CheckedToken token = check(HEADER, claims());

    assertThat(token.institutionId()).isEqualTo(UUID.fromString(TENANT));
    assertThat(token.sessionId()).isEqualTo("session-1");
    assertThat(token.issuedAt()).isEqualTo(NOW.getEpochSecond());
  }

  @Test
  void acceptsTheAudienceAsOneText() {
    Map<String, Object> claims = claims();
    claims.put("aud", "mentora-api");

    assertThat(refusalOf(HEADER, claims)).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"sub", "tid", "sid", "jti", "azp", "idp", "roles", "aud", "iat", "exp"})
  void refusesATokenWithoutARequiredClaim(String claim) {
    Map<String, Object> claims = claims();
    claims.remove(claim);

    assertThat(refusalOf(HEADER, claims)).isEqualTo(TokenRefusal.INVALID_CLAIMS);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"alg\":\"RS256\"}", "{\"alg\":\"HS256\",\"kid\":\"k1\"}"})
  void refusesAnotherAlgorithmOrAMissingKeyName(String header) {
    assertThat(refusalOf(header, claims())).isEqualTo(TokenRefusal.INVALID_CLAIMS);
  }

  @Test
  void refusesAnotherAudienceAndAnUpperCaseIdentifier() {
    Map<String, Object> audience = claims();
    audience.put("aud", List.of("classroom-service"));
    Map<String, Object> identifier = claims();
    identifier.put("tid", TENANT.toUpperCase(java.util.Locale.ROOT));

    assertThat(refusalOf(HEADER, audience)).isEqualTo(TokenRefusal.INVALID_CLAIMS);
    assertThat(refusalOf(HEADER, identifier)).isEqualTo(TokenRefusal.INVALID_CLAIMS);
  }

  @ParameterizedTest
  @ValueSource(longs = {301, 0})
  void refusesALifetimeOutOfTheAllowedOne(long lifetime) {
    Map<String, Object> claims = claims();
    claims.put("exp", NOW.getEpochSecond() + lifetime);

    assertThat(refusalOf(HEADER, claims)).isEqualTo(TokenRefusal.OUTSIDE_VALIDITY);
  }

  @ParameterizedTest
  @ValueSource(longs = {-361, 61})
  void refusesATokenOutsideItsValidityPeriod(long offset) {
    Map<String, Object> claims = claims();
    claims.put("iat", NOW.getEpochSecond() + offset);
    claims.put("exp", NOW.getEpochSecond() + offset + 300);

    assertThat(refusalOf(HEADER, claims)).isEqualTo(TokenRefusal.OUTSIDE_VALIDITY);
  }

  @Test
  void refusesWhatIsNotASignedToken() {
    assertThatThrownBy(() -> CheckedToken.of("opaque", "mentora-api", Duration.ofMinutes(5), NOW))
        .isInstanceOf(RefusedTokenException.class);
  }
}
