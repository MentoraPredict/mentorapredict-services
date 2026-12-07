package ec.edu.mentora.idn.interfaces.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;
import ec.edu.mentora.idn.domain.token.VerificationKey;
import java.util.List;

/** The keys identity-service publishes, in the form the token verifier reads. */
final class PublishedKeys {
  private PublishedKeys() {}

  static JWKSet asKeySet(List<VerificationKey> keys) {
    return new JWKSet(keys.stream().map(PublishedKeys::asKey).toList());
  }

  private static JWK asKey(VerificationKey key) {
    return new RSAKey.Builder(new Base64URL(key.modulus()), new Base64URL(key.exponent()))
        .keyID(key.keyId())
        .build();
  }
}
