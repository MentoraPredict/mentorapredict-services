package ec.edu.mentora.peo.interfaces;

import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Exposes PEO's real decoder solely to the integration-test harness. */
public final class DecoderPeoPrueba {
  private DecoderPeoPrueba() {}

  public static JwtDecoder crear(String issuer, String jwks, String audience) {
    return new JwtPeoConfig().jwtDecoder(issuer, jwks, audience);
  }
}
