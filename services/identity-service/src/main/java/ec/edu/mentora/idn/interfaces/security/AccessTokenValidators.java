package ec.edu.mentora.idn.interfaces.security;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;

/** Claim checks applied after the signature of a token has been verified. */
final class AccessTokenValidators {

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
