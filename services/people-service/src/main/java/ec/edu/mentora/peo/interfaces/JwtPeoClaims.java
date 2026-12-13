package ec.edu.mentora.peo.interfaces;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/** Claim rules for the existing institutional token contract. */
final class JwtPeoClaims {
  private JwtPeoClaims() {}

  static OAuth2TokenValidator<Jwt> audience(String audience) {
    return jwt -> {
      List<String> audiences = jwt.getAudience();
      return audiences != null && audiences.contains(audience)
          ? OAuth2TokenValidatorResult.success()
          : OAuth2TokenValidatorResult.failure(
              new OAuth2Error("invalid_token", "Required audience is missing", null));
    };
  }

  static OAuth2TokenValidator<Jwt> required() {
    return jwt -> {
      List<String> required =
          List.of("jti", "sub", "sid", "roles", "azp", "idp", "tid", "iat", "exp");
      boolean complete =
          required.stream()
              .allMatch(
                  claim ->
                      jwt.getClaims().containsKey(claim) && jwt.getClaims().get(claim) != null);
      return complete
          ? OAuth2TokenValidatorResult.success()
          : OAuth2TokenValidatorResult.failure(
              new OAuth2Error("invalid_token", "Required identity claims are missing", null));
    };
  }
}
