package ec.edu.mentora.idn.interfaces.security;

import java.util.Map;
import java.util.Objects;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;

/**
 * Converts the claims as Spring Security does, but refuses a token that does not say when it was
 * issued. The standard conversion invents that moment from the expiry, and a revoked user would
 * then pass with such a token. A claim validator is too late: it only sees the invented value.
 */
final class IssuedAtRequiredClaims implements Converter<Map<String, Object>, Map<String, Object>> {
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
