package ec.edu.mentora.attendance.infrastructure.security;

import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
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

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Component
class JwtActorProvider implements ActorProvider {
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
    @Nullable List<String> representedClaims =
        token.getClaimAsStringList("represented_student_ids");
    Set<UUID> represented =
        (representedClaims == null ? List.<String>of() : representedClaims)
            .stream()
                .map(value -> parseUuid(value, "represented_student_ids"))
                .collect(Collectors.toUnmodifiableSet());
    return new Actor(actorId, tenantId, roles, represented);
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
    return switch (value) {
      case "REP" -> Role.REPRESENTATIVE;
      case "DOC" -> Role.TEACHER;
      default -> null;
    };
  }
}
