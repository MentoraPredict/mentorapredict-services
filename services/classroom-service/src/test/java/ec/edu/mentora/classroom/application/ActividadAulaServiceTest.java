package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.ActividadHoraRepository;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.domain.ActividadHora;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.ContadoresActividad;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Registration and reading of the hourly activity of a classroom. */
class ActividadAulaServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:37:00Z");
  private static final Instant HORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AccesoAula acceso = mock(AccesoAula.class);
  private final ActividadHoraRepository actividad = mock(ActividadHoraRepository.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final ActividadAulaService servicio = new ActividadAulaService(acceso, actividad, reloj);

  @BeforeEach
  void preparar() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(acceso.cargarYExigirEscrituraActividad(AULA, actor())).thenReturn(aula());
  }

  @Test
  void registeringAddsTheCountersToTheCurrentHour() {
    ContadoresActividad delta = new ContadoresActividad(1, 0, 0, 0, 5);
    ActividadHora bucket = bucket(delta);
    when(actividad.registrar(AULA, HORA, delta, AHORA)).thenReturn(bucket);

    assertThat(servicio.registrar(AULA, delta, actor())).isEqualTo(bucket);
    verify(actividad).registrar(AULA, HORA, delta, AHORA);
  }

  @Test
  void aRegistrationWithoutCountersIsRejectedBeforeTouchingTheRepository() {
    assertThatThrownBy(() -> servicio.registrar(AULA, ContadoresActividad.CERO, actor()))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("counter");
    verifyNoInteractions(actividad);
  }

  @Test
  void listingRequiresTheReadRuleAndReturnsTheBuckets() {
    ActividadHora bucket = bucket(new ContadoresActividad(1, 0, 0, 0, 5));
    when(acceso.cargarYExigirLecturaActividad(AULA, actor())).thenReturn(aula());
    when(actividad.listar(AULA, null, null)).thenReturn(List.of(bucket));

    assertThat(servicio.listar(AULA, null, null, actor())).containsExactly(bucket);
  }

  private static Actor actor() {
    return new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  }

  private static Aula aula() {
    return new Aula(
        AULA,
        2026,
        UUID.randomUUID(),
        UUID.randomUUID(),
        DOCENTE,
        "Matematicas 2A",
        "MAT-2A",
        EstadoAula.ACTIVA,
        AHORA,
        AHORA);
  }

  private static ActividadHora bucket(ContadoresActividad contadores) {
    return new ActividadHora(AULA, HORA, contadores, AHORA, false);
  }
}
