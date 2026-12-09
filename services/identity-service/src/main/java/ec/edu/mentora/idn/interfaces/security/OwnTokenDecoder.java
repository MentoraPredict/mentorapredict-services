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
}
