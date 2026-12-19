package ec.edu.mentora.aud.interfaces.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class TrustedIssuersDecoderTest {
  private static final String IDENTITY = "http://identity.local";
  private static final String KEYCLOAK = "http://keycloak.local/realms/mentora";

  private final JwtDecoder identity = named("identity");
  private final JwtDecoder keycloak = named("keycloak");
  private final TrustedIssuersDecoder decoder =
      new TrustedIssuersDecoder(IDENTITY, identity, keycloak);

  @Test
  void aTokenOfIdentityServiceIsVerifiedWithItsKeys() {
    assertThat(decoder.decode(tokenOf(IDENTITY)).getSubject()).isEqualTo("identity");
  }

  @Test
  void aTokenOfKeycloakIsVerifiedByKeycloak() {
    assertThat(decoder.decode(tokenOf(KEYCLOAK)).getSubject()).isEqualTo("keycloak");
  }

  @Test
  void aTokenOfAnotherIssuerOrWithoutOneGoesToKeycloakWhichRejectsIt() {
    assertThat(decoder.decode(tokenOf("http://other.local")).getSubject()).isEqualTo("keycloak");
    String withoutIssuer = new PlainJWT(new JWTClaimsSet.Builder().build()).serialize();
    assertThat(decoder.decode(withoutIssuer).getSubject()).isEqualTo("keycloak");
  }

  @Test
  void textThatIsNotATokenGoesToKeycloak() {
    assertThat(decoder.decode("not a token").getSubject()).isEqualTo("keycloak");
    assertThatThrownBy(() -> new TrustedIssuersDecoder(IDENTITY, identity, reject()).decode("x"))
        .isInstanceOf(BadJwtException.class);
  }

  private static String tokenOf(String issuer) {
    return new PlainJWT(new JWTClaimsSet.Builder().issuer(issuer).build()).serialize();
  }

  private static JwtDecoder named(String name) {
    return token ->
        Jwt.withTokenValue(token)
            .header("alg", "none")
            .subject(name)
            .issuedAt(Instant.parse("2026-12-11T15:00:00Z"))
            .expiresAt(Instant.parse("2026-12-11T15:05:00Z"))
            .build();
  }

  private static JwtDecoder reject() {
    return token -> {
      throw new BadJwtException("rejected");
    };
  }
}
