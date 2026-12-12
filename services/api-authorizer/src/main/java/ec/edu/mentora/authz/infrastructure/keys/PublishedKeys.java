package ec.edu.mentora.authz.infrastructure.keys;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.util.Optional;

/** The key set an issuer publishes. */
final class PublishedKeys {
  private final JWKSet keys;

  private PublishedKeys(JWKSet keys) {
    this.keys = keys;
  }

  static PublishedKeys parse(String document) throws IOException {
    try {
      return new PublishedKeys(JWKSet.parse(document));
    } catch (ParseException unreadable) {
      throw new IOException("The key set cannot be read", unreadable);
    }
  }

  /** The RSA signing key with that identifier. */
  Optional<RSAPublicKey> find(String keyId) {
    if (keys.getKeyByKeyId(keyId) instanceof RSAKey key
        && !KeyUse.ENCRYPTION.equals(key.getKeyUse())) {
      try {
        return Optional.of(key.toRSAPublicKey());
      } catch (JOSEException unusable) {
        return Optional.empty();
      }
    }
    return Optional.empty();
  }
}
