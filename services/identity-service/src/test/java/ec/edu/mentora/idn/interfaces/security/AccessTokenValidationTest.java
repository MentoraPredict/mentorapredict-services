package ec.edu.mentora.idn.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** Tokens that must not authenticate, even with the claims of an administrator. */
@ConfiguredApiTest
class AccessTokenValidationTest {
  @Autowired private TestApi api;

  private final Map<String, Object> claims = TestAuthority.claims(TestInstallation.INSTITUTION);

  @ParameterizedTest
  @ValueSource(strings = {"iss", "aud", "exp", "iat", "sub"})
  void aRequiredClaimCannotBeMissing(String claim) {
    claims.remove(claim);

    assertThat(status(TestAuthority.token(claims))).isEqualTo(401);
  }

  @ParameterizedTest
  @ValueSource(strings = {"iss", "aud"})
  void theIssuerAndTheAudienceMustBeTheExpectedOnes(String claim) {
    claims.put(claim, "http://issuer.test/realms/other");

    assertThat(status(TestAuthority.token(claims))).isEqualTo(401);
  }

  @Test
  void anExpiredTokenIsRejected() {
    claims.put("iat", 1_000_000);
    claims.put("exp", 1_000_300);

    assertThat(status(TestAuthority.token(claims))).isEqualTo(401);
  }

  @Test
  void theSignatureMustBeOfAPublishedKey() {
    assertThat(status(TestAuthority.tokenOfAnotherKey(claims))).isEqualTo(401);
    assertThat(status(TestAuthority.unsignedToken(claims))).isEqualTo(401);
    assertThat(status("not-a-token")).isEqualTo(401);
  }

  @Test
  void alteringTheClaimsBreaksTheSignature() {
    String[] original = TestAuthority.token(claims).split("\\.", -1);
    claims.put("tid", UUID.randomUUID().toString());
    String[] altered = TestAuthority.token(claims).split("\\.", -1);

    assertThat(status(original[0] + "." + altered[1] + "." + original[2])).isEqualTo(401);
  }

  private int status(String token) {
    return api.call("POST", "/v1/accounts", token).status();
  }
}
