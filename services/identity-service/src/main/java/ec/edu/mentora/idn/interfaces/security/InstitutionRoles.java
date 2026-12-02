package ec.edu.mentora.idn.interfaces.security;

import java.util.Collection;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns the {@code roles} claim into authorities. Institution roles only count together with the
 * institution of the token. Platform roles grant nothing here: the service has no platform routes.
 */
final class InstitutionRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
  private static final String PLATFORM_PREFIX = "PLT_";

  @Override
  public Collection<GrantedAuthority> convert(Jwt token) {
    if (InstitutionClaim.of(token).isEmpty()
        || !(token.getClaims().get("roles") instanceof List<?> roles)) {
      return List.of();
    }
    return roles.stream()
        .filter(String.class::isInstance)
        .map(String.class::cast)
        .filter(role -> !role.startsWith(PLATFORM_PREFIX))
        .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
        .toList();
  }
}
