package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.jwk.RSAKey;
import ec.edu.mentora.idn.application.port.out.token.SigningKeyPort;
import ec.edu.mentora.idn.domain.token.AccessGrant.VerificationKey;
import ec.edu.mentora.idn.infrastructure.crypto.TokenIssuingConfiguration.SigningKeys;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Reads the keys once at startup; there are none when no key is configured. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TokenIssuerSettings.class)
class SigningKeyConfiguration {

  @Bean
  SigningKeyPort signingKeyPort(TokenIssuerSettings settings) {
    List<VerificationKey> published =
        settings.enabled()
            ? SigningKeys.load(settings).published().getKeys().stream()
                .map(key -> view((RSAKey) key.toPublicJWK()))
                .toList()
            : List.of();
    return () -> published;
  }

  private static VerificationKey view(RSAKey key) {
    return new VerificationKey(
        key.getKeyID(), key.getModulus().toString(), key.getPublicExponent().toString());
  }
}
