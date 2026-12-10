package ec.edu.mentora.idn.interfaces.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import ec.edu.mentora.idn.domain.token.VerificationKey;
import java.util.List;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;

/** Verifies the tokens identity-service signs, with its own keys and without any network call. */
final class OwnTokenDecoder {
  private OwnTokenDecoder() {}

  static JwtDecoder of(AccessTokenSettings settings, List<VerificationKey> keys) {
    DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
    processor.setJWSKeySelector(
        new JWSVerificationKeySelector<>(
            JWSAlgorithm.RS256, new ImmutableJWKSet<>(PublishedKeys.asKeySet(keys))));
    // The claims are checked by the validators below.
    processor.setJWTClaimsSetVerifier((claims, context) -> {});
    NimbusJwtDecoder decoder = new NimbusJwtDecoder(processor);
    decoder.setClaimSetConverter(new IssuedAtRequiredClaims());
    decoder.setJwtValidator(AccessTokenValidators.of(settings));
    return decoder;
  }

  /** The keys identity-service publishes, in the form the token verifier reads. */
  private static final class PublishedKeys {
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
}
