package ec.edu.mentora.assignment.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.assignment.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.assignment.application.port.out.ActorProvider.Rol;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** The actor of the ASG API comes from the claims of the Module A token. */
@SuppressWarnings("NullAway") // The missing-claim cases are the behaviour under test.
class JwtActorProviderTest {

  private static final UUID ACTOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");

  private final JwtActorProvider provider = new JwtActorProvider();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void readsTheActorTheInstitutionAndItsRoles() {
    authenticate(jwt(ACTOR.toString(), TENANT.toString(), List.of("ADM", "DOC", "UNKNOWN")));

    Actor actor = provider.actual();

    assertThat(actor.actorId()).isEqualTo(ACTOR);
    assertThat(actor.tenantId()).isEqualTo(TENANT);
    assertThat(actor.roles()).containsExactlyInAnyOrder(Rol.ADMINISTRADOR, Rol.DOCENTE);
    assertThat(actor.esDocente()).isTrue();
  }

  @Test
  void mapsEveryRoleOfModuleA() {
    authenticate(jwt(ACTOR.toString(), TENANT.toString(), List.of("EST", "REP")));

    Actor actor = provider.actual();

    assertThat(actor.roles()).containsExactlyInAnyOrder(Rol.ESTUDIANTE, Rol.REPRESENTANTE);
    assertThat(actor.esDocente()).isFalse();
  }

  @Test
  void aTokenWithoutRolesHasNoRoles() {
    authenticate(jwt(ACTOR.toString(), TENANT.toString(), null));

    assertThat(provider.actual().roles()).isEmpty();
  }

  @Test
  void rejectsARequestWithoutAToken() {
    assertThatThrownBy(provider::actual).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void rejectsANonJwtAuthentication() {
    SecurityContextHolder.getContext()
        .setAuthentication(new UsernamePasswordAuthenticationToken("user", "secret", List.of()));

    assertThatThrownBy(provider::actual).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void rejectsATokenWithoutTheActorClaim() {
    authenticate(jwt(null, TENANT.toString(), List.of("DOC")));

    assertThatThrownBy(provider::actual)
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageContaining("sub");
  }

  @Test
  void rejectsATokenWithoutTheInstitutionClaim() {
    authenticate(jwt(ACTOR.toString(), null, List.of("DOC")));

    assertThatThrownBy(provider::actual)
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageContaining("tid");
  }

  @Test
  void rejectsAnInvalidActorClaim() {
    authenticate(jwt("not-a-uuid", TENANT.toString(), List.of("DOC")));

    assertThatThrownBy(provider::actual)
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageContaining("sub");
  }

  @Test
  void rejectsAnInvalidInstitutionClaim() {
    authenticate(jwt(ACTOR.toString(), "not-a-uuid", List.of("DOC")));

    assertThatThrownBy(provider::actual)
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageContaining("tid");
  }

  private static void authenticate(Jwt jwt) {
    JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt);
    authentication.setAuthenticated(true);
    SecurityContextHolder.getContext().setAuthentication(authentication);
  }

  private static Jwt jwt(String subject, String tenant, List<String> roles) {
    Jwt.Builder builder =
        Jwt.withTokenValue("token")
            .header("alg", "none")
            .issuedAt(Instant.parse("2026-09-01T12:00:00Z"))
            .expiresAt(Instant.parse("2026-09-01T13:00:00Z"));
    if (subject != null) {
      builder.subject(subject);
    }
    if (tenant != null) {
      builder.claim("tid", tenant);
    }
    if (roles != null) {
      builder.claim("roles", roles);
    }
    return builder.build();
  }
}
