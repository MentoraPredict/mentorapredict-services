package ec.edu.mentora.idn.infrastructure.crypto;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * How this installation signs tokens. Keys are files outside the database and the repository.
 *
 * @param issuer value of {@code iss}. Empty, together with the key, means no tokens are issued
 * @param signingKey file with the RSA private key (PKCS#8 PEM) that signs new tokens
 * @param publishedKeys files with other RSA public keys (X.509 PEM) to publish during a rotation
 */
@ConfigurationProperties("mentora.token-issuer")
record TokenIssuerSettings(
    @DefaultValue("") String issuer,
    @DefaultValue("") String signingKey,
    @DefaultValue List<String> publishedKeys) {

  TokenIssuerSettings {
    if (issuer.isBlank() != signingKey.isBlank()) {
      throw new IllegalStateException("Set both the token issuer and its signing key, or neither");
    }
    publishedKeys = publishedKeys.stream().filter(file -> !file.isBlank()).toList();
  }

  boolean enabled() {
    return !issuer.isBlank();
  }
}
