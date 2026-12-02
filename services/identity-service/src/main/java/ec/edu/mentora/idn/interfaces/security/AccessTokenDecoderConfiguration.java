package ec.edu.mentora.idn.interfaces.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Builds the verifier of access tokens. The public keys are read on the first token, not at start.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessTokenSettings.class)
class AccessTokenDecoderConfiguration {

  @Bean
  JwtDecoder accessTokenDecoder(AccessTokenSettings settings) {
    if (!settings.configured()) {
      // The service still starts, and every token is rejected.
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
