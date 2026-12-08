package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.jwk.JWKSet;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Publishes the public keys of the tokens; there are none when no key is configured. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TokenIssuerSettings.class)
class SigningKeyConfiguration {

  @Bean
  JWKSet publishedSigningKeys(TokenIssuerSettings settings) {
    return settings.enabled() ? SigningKeys.load(settings).published() : new JWKSet();
  }
}
