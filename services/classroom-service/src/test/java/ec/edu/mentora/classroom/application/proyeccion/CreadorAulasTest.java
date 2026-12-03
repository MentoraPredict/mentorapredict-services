package ec.edu.mentora.classroom.application.proyeccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.EventosAula;
import ec.edu.mentora.classroom.application.evento.AsignacionDocente;
import ec.edu.mentora.classroom.application.evento.DistributivoPublicado;
import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.port.out.DocenteProyeccion;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreadorAulasTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID ANIO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID ASIGNATURA_1 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID ASIGNATURA_2 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d2");
  private static final UUID ASIGNATURA_3 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d3");
  private static final UUID DOCENTE_1 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID DOCENTE_2 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID DOCENTE_3 = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e3");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AulaProyeccion aulas = mock(AulaProyeccion.class);
  private final DocenteProyeccion docentes = mock(DocenteProyeccion.class);
  private final MiembroProyeccion miembros = mock(MiembroProyeccion.class);
  private final EventoOutboxPort outbox = mock(EventoOutboxPort.class);
  private final EventosAula eventos = mock(EventosAula.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final CreadorAulas creador =
      new CreadorAulas(aulas, docentes, miembros, outbox, eventos, reloj);

  @BeforeEach
  void prepararContexto() {
    TenantContext.set(TENANT);
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(eventos.aulaCreada(any(), any())).thenReturn(evento());
    when(aulas.crear(any()))
        .thenAnswer(
            invocacion ->
                new AulaProyeccion.Resultado(
                    invocacion.getArgument(0, AulaDistribuida.class).id(), true));
  }

  @AfterEach
  void limpiarContexto() {
    TenantContext.clear();
  }

  @Test
  void threeSubjectsCreateThreeClassroomsWithTheirTitularTeacher() {
    List<UUID> ids = creador.crear(distributivo());

    assertThat(ids).hasSize(3).doesNotHaveDuplicates();
    verify(aulas, times(3)).crear(any());
    verify(docentes, times(3)).asignarTitular(any(), any());
    verify(miembros, times(3)).activar(any(), any(), eq(RolMiembro.DOCENTE), isNull());
    verify(outbox, times(3)).guardar(any());
  }

  @Test
  void theSameDistributionAlwaysProducesTheSameClassrooms() {
    assertThat(creador.crear(distributivo()))
        .containsExactlyElementsOf(creador.crear(distributivo()));
  }

  @Test
  void anExistingClassroomKeepsTheIdentifierAndDoesNotProduceASecondEvent() {
    UUID existente = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
    doReturn(new AulaProyeccion.Resultado(existente, false)).when(aulas).crear(any());

    assertThat(creador.crear(distributivo())).containsOnly(existente);
    verify(docentes, times(3)).asignarTitular(eq(existente), any());
    verify(outbox, never()).guardar(any());
  }

  private static OutboxEvent evento() {
    return new OutboxEvent(
        TENANT,
        UUID.randomUUID(),
        "Aula",
        UUID.randomUUID(),
        "AulaCreada",
        "correlacion",
        AHORA,
        Map.of("aulaId", UUID.randomUUID()));
  }

  private static DistributivoPublicado distributivo() {
    return new DistributivoPublicado(
        ANIO,
        2026,
        PARALELO,
        "2A",
        List.of(
            new AsignacionDocente(ASIGNATURA_1, "Matematicas", DOCENTE_1),
            new AsignacionDocente(ASIGNATURA_2, "Fisica", DOCENTE_2),
            new AsignacionDocente(ASIGNATURA_3, "Quimica", DOCENTE_3)));
  }
}
