package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.in.CrearActividadCalendarioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.CalendarioRepository;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.domain.ActividadCalendario;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.classroom.domain.TipoActividadCalendario;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Creation and listing of the calendar of the classrooms. */
class CalendarioAulaServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID OTRA_AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a2");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID NUEVA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID EXISTENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AccesoAula acceso = mock(AccesoAula.class);
  private final AulaRepository aulas = mock(AulaRepository.class);
  private final CalendarioRepository calendario = mock(CalendarioRepository.class);
  private final IdempotenciaRepository idempotencia = mock(IdempotenciaRepository.class);
  private final CacheAulaPort cache = mock(CacheAulaPort.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final CalendarioAulaService servicio =
      new CalendarioAulaService(acceso, aulas, calendario, idempotencia, cache, reloj, ids);

  @BeforeEach
  void preparar() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(acceso.cargarParaEscritura(AULA, actor())).thenReturn(aula());
  }

  @Test
  void creatingANewEntrySavesItAndInvalidatesTheCache() {
    when(idempotencia.reservar("clave-1", "crear-actividad-calendario", NUEVA))
        .thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVA);

    ResultadoCalendario resultado = servicio.crear(AULA, comando(), "clave-1", actor());

    assertThat(resultado.creada()).isTrue();
    assertThat(resultado.actividad().id()).isEqualTo(NUEVA);
    assertThat(resultado.actividad().creadaPor()).isEqualTo(DOCENTE);
    verify(calendario).save(resultado.actividad());
    verify(cache).invalidarAula(TENANT, AULA);
  }

  @Test
  void aRepeatedKeyReturnsTheStoredEntry() {
    ActividadCalendario existente = actividad(EXISTENTE);
    when(idempotencia.reservar("clave-1", "crear-actividad-calendario", NUEVA))
        .thenReturn(Optional.of(EXISTENTE));
    when(ids.newId()).thenReturn(NUEVA);
    when(calendario.find(AULA, EXISTENTE)).thenReturn(Optional.of(existente));

    ResultadoCalendario resultado = servicio.crear(AULA, comando(), "clave-1", actor());

    assertThat(resultado.creada()).isFalse();
    assertThat(resultado.actividad()).isEqualTo(existente);
    verify(calendario, never()).save(any());
  }

  @Test
  void aBlankKeyIsRejected() {
    assertThatThrownBy(() -> servicio.crear(AULA, comando(), "  ", actor()))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Idempotency-Key");
  }

  @Test
  void listingOneClassroomRequiresReadAccess() {
    ActividadCalendario existente = actividad(EXISTENTE);
    when(acceso.cargarYExigirLectura(AULA, actor())).thenReturn(aula());
    when(calendario.listarPorAula(AULA, null, null)).thenReturn(List.of(existente));

    assertThat(servicio.listarDeAula(AULA, null, null, actor())).containsExactly(existente);
  }

  @Test
  void theAgendaReadsEveryVisibleClassroom() {
    ActividadCalendario existente = actividad(EXISTENTE);
    when(aulas.listarIdsVisibles(DOCENTE, false)).thenReturn(List.of(AULA, OTRA_AULA));
    when(calendario.listarPorAulas(List.of(AULA, OTRA_AULA), null, null))
        .thenReturn(List.of(existente));

    assertThat(servicio.listarDelActor(null, null, actor())).containsExactly(existente);
  }

  @Test
  void anActorWithoutVisibleClassroomsGetsAnEmptyAgenda() {
    when(aulas.listarIdsVisibles(DOCENTE, false)).thenReturn(List.of());

    assertThat(servicio.listarDelActor(null, null, actor())).isEmpty();
    verify(calendario, never()).listarPorAulas(any(), any(), any());
  }

  private static Actor actor() {
    return new Actor(DOCENTE, TENANT, Set.of(Rol.DOCENTE));
  }

  private static CrearActividadCalendarioCommand comando() {
    return new CrearActividadCalendarioCommand(
        "Examen",
        "Examen de la unidad 1",
        TipoActividadCalendario.EVALUACION,
        Instant.parse("2026-09-10T14:00:00Z"),
        Instant.parse("2026-09-10T16:00:00Z"),
        false);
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

  private static ActividadCalendario actividad(UUID id) {
    return new ActividadCalendario(
        id,
        AULA,
        "Examen",
        "Examen de la unidad 1",
        TipoActividadCalendario.EVALUACION,
        Instant.parse("2026-09-10T14:00:00Z"),
        Instant.parse("2026-09-10T16:00:00Z"),
        false,
        DOCENTE,
        AHORA);
  }
}
