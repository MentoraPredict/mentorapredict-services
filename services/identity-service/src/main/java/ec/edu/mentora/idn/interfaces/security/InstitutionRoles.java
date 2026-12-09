package ec.edu.mentora.idn.interfaces.security;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.installation.ReadInstallationUseCase;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns the {@code roles} claim into authorities. Institution roles only count when the token names
 * the institution of this installation: a valid token of another one grants nothing, and neither
 * does any token while that identifier cannot be read. Platform roles grant nothing here: the
 * service has no platform routes.
 */
final class InstitutionRoles implements Converter<Jwt, Collection<GrantedAuthority>> {
  /** Held by every valid token of the institution, with roles or without them. */
  static final String MEMBER = "INSTITUTION_MEMBER";

  private static final String PLATFORM_PREFIX = "PLT_";

  private final ReadInstallationUseCase installation;

  InstitutionRoles(ReadInstallationUseCase installation) {
    this.installation = installation;
  }

  @Override
  public Collection<GrantedAuthority> convert(Jwt token) {
    if (!isOfThisInstallation(token)) {
      return List.of();
    }
    List<?> roles = token.getClaims().get("roles") instanceof List<?> claimed ? claimed : List.of();
    Stream<String> granted =
        roles.stream()
            .filter(String.class::isInstance)
            .map(String.class::cast)
            .filter(role -> !role.startsWith(PLATFORM_PREFIX))
            .map(role -> "ROLE_" + role);
    return Stream.concat(Stream.of(MEMBER), granted)
        .<GrantedAuthority>map(SimpleGrantedAuthority::new)
        .toList();
  }

  private boolean isOfThisInstallation(Jwt token) {
    Optional<UUID> institution = InstitutionClaim.of(token);
    if (institution.isEmpty()) {
      return false;
    }
    try {
      return institution.get().equals(installation.institutionId());
    } catch (ServiceUnavailableException unavailable) {
      return false;
    }
  }
}
