package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.token.AccessTokenIssuerPort;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Wires the issuer of access tokens. */
@Configuration(proxyBeanMethods = false)
class TokenIssuingConfiguration {

  @Bean
  AccessTokenIssuerPort accessTokenIssuer(
      TokenIssuerSettings settings,
      @Value("${mentora.security.access-token.audience:mentora-api}") String audience) {
    if (!settings.enabled()) {
      return grant -> {
        throw new ServiceUnavailableException("Token issuing is not configured");
      };
    }
    SigningKeys keys = SigningKeys.load(settings);
    return new NimbusAccessTokenIssuer(
        new NimbusJwtEncoder(new ImmutableJWKSet<>(keys.signing())),
        new AccessTokenParameters(settings.issuer(), audience, keys.currentKeyId()),
        Clock.systemUTC());
  }
}
