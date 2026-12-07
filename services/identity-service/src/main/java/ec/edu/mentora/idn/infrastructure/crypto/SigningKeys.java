package ec.edu.mentora.idn.infrastructure.crypto;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.List;

/**
 * The key that signs and the keys that are published. Each key is identified by its thumbprint, so
 * the identifier never has to be configured.
 */
final class SigningKeys {
  private static final int MIN_BITS = 2048;

  private final RSAKey current;
  private final JWKSet published;

  private SigningKeys(RSAKey current, List<JWK> published) {
    this.current = current;
    this.published = new JWKSet(published);
  }

  static SigningKeys load(TokenIssuerSettings settings) {
    RSAPrivateCrtKey privateKey = PemKeys.privateKey(settings.signingKey());
    RSAKey publicPart = identified(PemKeys.publicPartOf(privateKey));
    RSAKey current = new RSAKey.Builder(publicPart).privateKey(privateKey).build();
    List<JWK> published = new ArrayList<>();
    published.add(publicPart);
    for (String file : settings.publishedKeys()) {
      published.add(identified(PemKeys.publicKey(file)));
    }
    return new SigningKeys(current, published);
  }

  /** The private key that signs new tokens. */
  JWKSet signing() {
    return new JWKSet(current);
  }

  /** Public keys only: the current one first. */
  JWKSet published() {
    return published;
  }

  String currentKeyId() {
    return current.getKeyID();
  }

  private static RSAKey identified(RSAPublicKey key) {
    if (key.getModulus().bitLength() < MIN_BITS) {
      throw new IllegalStateException("Signing keys need at least 2048 bits");
    }
    try {
      return new RSAKey.Builder(key).keyIDFromThumbprint().build();
    } catch (JOSEException failure) {
      throw new IllegalStateException(failure);
    }
  }
}
