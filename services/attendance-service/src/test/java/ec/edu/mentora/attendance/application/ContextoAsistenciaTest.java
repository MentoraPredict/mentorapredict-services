package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContextoAsistenciaTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID OTHER_TENANT = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final UUID NEW_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");

  private final ActorProvider actors = mock(ActorProvider.class);
  private final AutorizacionAsistencia autorizacion = mock(AutorizacionAsistencia.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final ContextoAsistencia contexto =
      new ContextoAsistencia(actors, autorizacion, () -> Clock.fixed(NOW, ZoneOffset.UTC), ids);

  @Test
  void acceptsAnAbsentDeclaredTenantAndUsesTheToken() {
    givenActor();

    assertThat(contexto.actor(null).tenantId()).isEqualTo(TENANT);
  }

  @Test
  void acceptsADeclaredTenantThatMatchesTheToken() {
    givenActor();

    assertThat(contexto.actor(TENANT).actorId()).isEqualTo(ACTOR);
  }

  @Test
  void rejectsADeclaredTenantThatDoesNotMatchTheToken() {
    givenActor();

    assertThatThrownBy(() -> contexto.actor(OTHER_TENANT)).isInstanceOf(SecurityException.class);
  }

  @Test
  void exposesTheServerClockAndIdentifierGenerator() {
    when(ids.newId()).thenReturn(NEW_ID);

    assertThat(contexto.now()).isEqualTo(NOW);
    assertThat(contexto.newId()).isEqualTo(NEW_ID);
    assertThat(contexto.autorizacion()).isSameAs(autorizacion);
  }

  private void givenActor() {
    when(actors.currentActor()).thenReturn(new Actor(ACTOR, TENANT, Set.of(Role.TEACHER)));
  }
}
