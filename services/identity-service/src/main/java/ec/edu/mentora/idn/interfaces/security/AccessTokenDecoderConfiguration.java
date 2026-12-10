package ec.edu.mentora.idn.interfaces.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.Base64URL;
import com.nimbusds.jwt.JWTParser;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import ec.edu.mentora.idn.application.port.in.token.ReadSigningKeysUseCase;
import ec.edu.mentora.idn.domain.token.AccessGrant.VerificationKey;
import java.text.ParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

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

  /** Verifies the tokens of the configured external issuer, today Keycloak. */
  static final class ExternalTokenDecoder {
    private ExternalTokenDecoder() {}

    /** The public keys are read on the first token, not at start. */
    static JwtDecoder of(AccessTokenSettings settings) {
      if (!settings.configured()) {
        // The service still starts, and every such token is rejected.
        return token -> {
          throw new BadJwtException("Access tokens are not configured");
        };
      }
      NimbusJwtDecoder decoder =
          NimbusJwtDecoder.withJwkSetUri(settings.keysAddress())
              .jwsAlgorithm(SignatureAlgorithm.RS256)
              .build();
      decoder.setClaimSetConverter(new IssuedAtRequiredClaims());
      decoder.setJwtValidator(AccessTokenValidators.of(settings));
      return decoder;
    }
  }

  /** Verifies the tokens identity-service signs, with its own keys and without any network call. */
  private static final class OwnTokenDecoder {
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

  /**
   * Chooses who verifies a token by the issuer it claims. The claim is only used to choose: the
   * chosen decoder checks the signature with the keys of that issuer and the issuer again.
   */
  private static final class TrustedIssuersDecoder implements JwtDecoder {
    private final String ownIssuer;
    private final JwtDecoder own;
    private final JwtDecoder external;

    TrustedIssuersDecoder(String ownIssuer, JwtDecoder own, JwtDecoder external) {
      this.ownIssuer = ownIssuer;
      this.own = own;
      this.external = external;
    }

    @Override
    public Jwt decode(String token) {
      return ownIssuer.equals(claimedIssuer(token)) ? own.decode(token) : external.decode(token);
    }

    private static String claimedIssuer(String token) {
      try {
        String issuer = JWTParser.parse(token).getJWTClaimsSet().getIssuer();
        return issuer == null ? "" : issuer;
      } catch (ParseException unreadable) {
        // The external decoder rejects it with the proper error.
        return "";
      }
    }
  }

  /** Claim checks applied after the signature of a token has been verified. */
  private static final class AccessTokenValidators {

    private AccessTokenValidators() {}

    /** Issuer, validity period, audience, and the presence of expiry and subject. */
    static OAuth2TokenValidator<Jwt> of(AccessTokenSettings settings) {
      return JwtValidators.createDefaultWithValidators(
          List.of(
              JwtValidators.createDefaultWithIssuer(settings.issuer()),
              new JwtClaimValidator<List<String>>(
                  "aud", audience -> audience != null && audience.contains(settings.audience())),
              // The default time check accepts a token without expiry.
              new JwtClaimValidator<Object>("exp", expiry -> expiry != null),
              new JwtClaimValidator<Object>("sub", subject -> subject != null)));
    }
  }

  /**
   * Converts the claims as Spring Security does, but refuses a token that does not say when it was
   * issued. The standard conversion invents that moment from the expiry, and a revoked user would
   * then pass with such a token. A claim validator is too late: it only sees the invented value.
   */
  private static final class IssuedAtRequiredClaims
      implements Converter<Map<String, Object>, Map<String, Object>> {
    private final MappedJwtClaimSetConverter standard =
        MappedJwtClaimSetConverter.withDefaults(Map.of());

    @Override
    public Map<String, Object> convert(Map<String, Object> claims) {
      if (claims.get("iat") == null) {
        throw new IllegalArgumentException("The token does not say when it was issued");
      }
      return Objects.requireNonNull(standard.convert(claims));
    }
  }
}
