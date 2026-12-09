package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.port.in.token.ReadSigningKeysUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/** Builds the verifier of access tokens: those of identity-service and those of Keycloak. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccessTokenSettings.class)
class AccessTokenDecoderConfiguration {

  @Bean
  JwtDecoder accessTokenDecoder(
      AccessTokenSettings settings,
      ReadSigningKeysUseCase ownKeys,
      @Value("${mentora.token-issuer.issuer:}") String ownIssuer) {
    JwtDecoder external = ExternalTokenDecoder.of(settings);
    if (ownIssuer.isBlank()) {
      return external;
    }
    AccessTokenSettings own = new AccessTokenSettings(ownIssuer, "", settings.audience());
    return new TrustedIssuersDecoder(
        ownIssuer, OwnTokenDecoder.of(own, ownKeys.execute()), external);
  }
}
