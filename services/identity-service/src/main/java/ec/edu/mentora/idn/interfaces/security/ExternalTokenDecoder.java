package ec.edu.mentora.idn.interfaces.security;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Verifies the tokens of the configured external issuer, today Keycloak. */
final class ExternalTokenDecoder {
  private ExternalTokenDecoder() {}

  /** The public keys are read on the first token, not at start. */
  static JwtDecoder of(AccessTokenSettings settings) {
    if (!settings.configured()) {
      // The service still starts, and every such token is rejected.
      return token -> {
        throw new BadJwtException("Access tokens are not configured");
      };
    }
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(settings.keysAddress())
            .jwsAlgorithm(SignatureAlgorithm.RS256)
            .build();
    decoder.setClaimSetConverter(new IssuedAtRequiredClaims());
    decoder.setJwtValidator(AccessTokenValidators.of(settings));
    return decoder;
  }
}
