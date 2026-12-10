package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import ec.edu.mentora.idn.domain.token.AccessGrant;
import ec.edu.mentora.idn.domain.token.AccessGrant.SignIn;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import tools.jackson.databind.json.JsonMapper;

/** The tokens identity-service signs, accepted next to those of the external issuer. */
@ApiTest
@ContextConfiguration(initializers = {TestAuthorityInitializer.class, OwnIssuerInitializer.class})
class OwnTokenTest {
  private static final String ROUTE = "/v1/permissions";

  @Autowired private TestApi api;
  @Autowired private AccessTokenIssuerPort issuer;

  private final UUID institution = TestInstallation.INSTITUTION;

  @Test
  void itsOwnTokenOpensARouteOfTheRoleItCarries() {
    assertThat(api.call("GET", ROUTE, issued("ADM")).status()).isEqualTo(200);
    assertThat(api.call("GET", ROUTE, issued("DOC")).status()).isEqualTo(403);
  }

  @Test
  void theTokenCarriesTheAgreedClaims() {
    String payload = issued("ADM").split("\\.", -1)[1];
    Map<?, ?> claims =
        JsonMapper.builder()
            .build()
            .readValue(
                new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8),
                Map.class);

    assertThat(claims.keySet().stream().map(String::valueOf))
        .containsExactlyInAnyOrder(
            "iss", "aud", "exp", "iat", "jti", "sub", "sid", "tid", "roles", "azp", "idp", "amr");
    assertThat(claims.get("tid")).isEqualTo(institution.toString());
  }

  @Test
  void theExternalTokensAreStillAccepted() {
    String external = TestAuthority.token(TestAuthority.claims(institution));

    assertThat(api.call("GET", ROUTE, external).status()).isEqualTo(200);
  }

  @Test
  void anotherKeyCannotClaimToBeIdentityService() {
    Map<String, Object> claims = TestAuthority.claims(institution);
    claims.put("iss", OwnIssuerInitializer.ISSUER);
    claims.put("exp", Instant.now().getEpochSecond() + 300);

    assertThat(api.call("GET", ROUTE, TestAuthority.token(claims)).status()).isEqualTo(401);
  }

  @Test
  void publishesItsPublicKeyWithoutAskingForAToken() {
    TestApi.Reply reply = api.call("GET", "/oauth2/jwks", "");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("\"kty\":\"RSA\"", "\"kid\":", "\"n\":");
    assertThat(reply.body()).doesNotContain("\"d\":", "\"p\":", "\"q\":");
  }

  private String issued(String role) {
    SignIn signIn = new SignIn(UUID.randomUUID(), "propio", List.of("pwd", "otp"), "web");
    return issuer
        .issue(new AccessGrant(institution, UUID.randomUUID(), Set.of(role), signIn))
        .value();
  }
}
