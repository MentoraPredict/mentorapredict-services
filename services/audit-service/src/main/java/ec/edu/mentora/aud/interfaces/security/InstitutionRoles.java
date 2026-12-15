package ec.edu.mentora.aud.interfaces.security;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The roles of a validated token, as authorities. A token grants nothing unless its {@code tid}
 * claim names an institution, and platform roles grant nothing here: the service has no platform
 * routes.
 */
final class InstitutionRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
  private static final String PLATFORM_PREFIX = "PLT_";

  /** The same lower case form that the realm accepts for the user attribute. */
  private static final Pattern UUID_TEXT =
      Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

  @Override
  public Collection<GrantedAuthority> convert(Jwt token) {
    if (institution(token).isEmpty()) {
      return List.of();
    }
    List<?> roles = token.getClaims().get("roles") instanceof List<?> claimed ? claimed : List.of();
    return roles.stream()
        .filter(String.class::isInstance)
        .map(String.class::cast)
        .filter(role -> !role.startsWith(PLATFORM_PREFIX))
        .map(role -> "ROLE_" + role)
        .<GrantedAuthority>map(SimpleGrantedAuthority::new)
        .toList();
  }

  /** The institution of a validated token: its {@code tid} claim, when it is one UUID. */
  static Optional<UUID> institution(Jwt token) {
    return token.getClaims().get("tid") instanceof String text && UUID_TEXT.matcher(text).matches()
        ? Optional.of(UUID.fromString(text))
        : Optional.empty();
  }

  /** The user of a validated token: its {@code sub} claim, when it is one UUID. */
  static Optional<UUID> user(Jwt token) {
    String subject = token.getSubject();
    return subject != null && UUID_TEXT.matcher(subject).matches()
        ? Optional.of(UUID.fromString(subject))
        : Optional.empty();
  }
}
