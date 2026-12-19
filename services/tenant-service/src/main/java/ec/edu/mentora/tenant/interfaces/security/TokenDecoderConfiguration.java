package ec.edu.mentora.tenant.interfaces.security;

import com.nimbusds.jwt.JWTParser;
import java.text.ParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/** Builds the verifier of access tokens: those of Keycloak and those of identity-service. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TokenSettings.class)
class TokenDecoderConfiguration {

  @Bean
  JwtDecoder accessTokenDecoder(TokenSettings settings) {
    Map<String, JwtDecoder> byIssuer = new HashMap<>();
    settings
        .trustedKeys()
        .forEach(
            (issuer, keys) -> byIssuer.put(issuer, decoder(issuer, keys, settings.audience())));
    return new TrustedIssuersDecoder(byIssuer);
  }

  /** The public keys are read on the first token, not at start. */
  private static JwtDecoder decoder(String issuer, String keysAddress, String audience) {
    NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withJwkSetUri(keysAddress).jwsAlgorithm(SignatureAlgorithm.RS256).build();
    decoder.setJwtValidator(validators(issuer, audience));
    return decoder;
  }

  /** Issuer, validity period, audience, and the presence of expiry and subject. */
  private static OAuth2TokenValidator<Jwt> validators(String issuer, String audience) {
    return JwtValidators.createDefaultWithValidators(
        List.of(
            JwtValidators.createDefaultWithIssuer(issuer),
            new JwtClaimValidator<List<String>>(
                "aud", claimed -> claimed != null && claimed.contains(audience)),
            // The default time check accepts a token without expiry.
            new JwtClaimValidator<Object>("exp", expiry -> expiry != null),
            new JwtClaimValidator<Object>("sub", subject -> subject != null)));
  }

  /**
   * Chooses who verifies a token by the issuer it claims. The claim is only used to choose: the
   * chosen decoder checks the signature with the keys of that issuer and the issuer again. A token
   * of an issuer that is not trusted, or any token when none is configured, is rejected.
   */
  private static final class TrustedIssuersDecoder implements JwtDecoder {
    private final Map<String, JwtDecoder> byIssuer;

    TrustedIssuersDecoder(Map<String, JwtDecoder> byIssuer) {
      this.byIssuer = Map.copyOf(byIssuer);
    }

    @Override
    public Jwt decode(String token) {
      JwtDecoder decoder = byIssuer.get(claimedIssuer(token));
      if (decoder == null) {
        throw new BadJwtException("The issuer of the token is not trusted");
      }
      return decoder.decode(token);
    }

    private static String claimedIssuer(String token) {
      try {
        String issuer = JWTParser.parse(token).getJWTClaimsSet().getIssuer();
        return issuer == null ? "" : issuer;
      } catch (ParseException unreadable) {
        return "";
      }
    }
  }
}
