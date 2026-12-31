package ec.edu.mentora.assignment.infrastructure.security;

import ec.edu.mentora.assignment.application.port.out.ActorProvider;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Rol;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Reads the actor, institution and roles of the Module A access token. */
@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class JwtActorProvider implements ActorProvider {

  @Override
  public Actor actual() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
        || !authentication.isAuthenticated()) {
      throw new AccessDeniedException("A valid bearer token is required");
    }
    var token = jwtAuthentication.getToken();
    UUID actorId = parseUuid(token.getSubject(), "sub");
    UUID tenantId = parseUuid(token.getClaimAsString("tid"), "tid");
    @Nullable List<String> roleClaims = token.getClaimAsStringList("roles");
    Set<Rol> roles =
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
  private static Rol mapRole(String value) {
    return switch (value) {
      case "ADM" -> Rol.ADMINISTRADOR;
      case "DOC" -> Rol.DOCENTE;
      case "EST" -> Rol.ESTUDIANTE;
      case "REP" -> Rol.REPRESENTANTE;
      default -> null;
    };
  }
}
