package ec.edu.mentora.peo.interfaces;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtPeoConfigTest {
  @Test
  void acceptsIdentityShapedTokenFromConfiguredIssuer() throws Exception {
    try (SyntheticJwks fixture = new SyntheticJwks()) {
      var decoder =
          new JwtPeoConfig()
              .jwtDecoder("https://issuer.example.test", fixture.uri(), "mentora-api");
      var jwt = decoder.decode(fixture.token("identity"));
      assertThat(jwt.getSubject()).isEqualTo("018f0000-0000-7000-8000-000000000002");
      assertThat(jwt.getClaimAsString("tid")).isEqualTo("018f0000-0000-7000-8000-000000000001");
      assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADM");
      assertThat(jwt.getExpiresAt()).isNotNull();
    }
  }

  @Test
  void rejectsSignedTokenWithoutExpiry() throws Exception {
    try (SyntheticJwks fixture = new SyntheticJwks()) {
      var decoder =
          new JwtPeoConfig()
              .jwtDecoder("https://issuer.example.test", fixture.uri(), "mentora-api");
      String token = fixture.token("missing-exp");
      assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }
  }

  @Test
  void verifiesRealSignaturesIssuerAudienceAndExpiry() throws Exception {
    try (SyntheticJwks fixture = new SyntheticJwks()) {
      var decoder =
          new JwtPeoConfig()
              .jwtDecoder("https://issuer.example.test", fixture.uri(), "mentora-api");
      assertThat(decoder.decode(fixture.token("good")).getSubject()).isEqualTo("synthetic-user");
      for (String kind :
          new String[] {
            "signature",
            "issuer",
            "audience",
            "expired",
            "future-nbf",
            "missing-sub",
            "missing-tid",
            "missing-roles",
            "missing-idp"
          }) {
        String token = fixture.token(kind);
        assertThatThrownBy(() -> decoder.decode(token)).as(kind).isInstanceOf(JwtException.class);
      }
    }
  }
}
