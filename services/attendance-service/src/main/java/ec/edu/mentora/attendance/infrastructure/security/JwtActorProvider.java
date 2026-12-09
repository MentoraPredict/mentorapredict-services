package ec.edu.mentora.attendance.infrastructure.security;

import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Reads the actor and the institution from the validated Module A access token. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class JwtActorProvider implements ActorProvider {
  private static final Map<String, Role> ROLES =
      Map.ofEntries(
          Map.entry("ADM", Role.ADMINISTRATOR),
          Map.entry("AUT", Role.AUTHORITY),
          Map.entry("SEC", Role.SECRETARY),
          Map.entry("INS", Role.INSPECTOR),
          Map.entry("DOC", Role.TEACHER),
          Map.entry("EST", Role.STUDENT),
          Map.entry("REP", Role.REPRESENTATIVE),
          Map.entry("DEC", Role.COUNSELOR),
          Map.entry("FIN", Role.FINANCE),
          Map.entry("CTE", Role.COORDINATOR));

  @Override
  public Actor currentActor() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (!(auth instanceof JwtAuthenticationToken jwtAuth) || !auth.isAuthenticated()) {
      throw new AccessDeniedException("A valid bearer token is required");
    }
    var token = jwtAuth.getToken();
    UUID actorId = parseUuid(token.getSubject(), "sub");
    UUID tenantId = parseUuid(token.getClaimAsString("tid"), "tid");
    @Nullable List<String> roleClaims = token.getClaimAsStringList("roles");
    Set<Role> roles =
        (roleClaims == null ? List.<String>of() : roleClaims)
            .stream()
                .map(JwtActorProvider::mapRole)
                .filter(role -> role != null)
                .collect(Collectors.toUnmodifiableSet());
    return new Actor(actorId, tenantId, roles);
  }

  private static UUID parseUuid(@Nullable String value, String claim) {
    if (value == null) {
      throw new AccessDeniedException("The bearer token is missing the " + claim + " claim");
    }
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException exception) {
      throw new AccessDeniedException("The bearer token has an invalid " + claim + " claim");
    }
  }

  @Nullable
  private static Role mapRole(String value) {
    return ROLES.get(value);
  }
}
