package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.correlation.CorrelationContext;
import ec.edu.mentora.platform.id.IdGenerator;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The four classroom events share one envelope and carry identifiers and timestamps only. */
class EventosAulaTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final IdGenerator ids = mock(IdGenerator.class);
  private final EventosAula eventos = new EventosAula(ids);

  @Test
  void theCreatedEventCarriesTheClassroomIdentifiers() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.aulaCreada(TENANT, aula());

    assertThat(evento.tenantId()).isEqualTo(TENANT);
    assertThat(evento.agregadoTipo()).isEqualTo("Aula");
    assertThat(evento.agregadoId()).isEqualTo(AULA);
    assertThat(evento.tipo()).isEqualTo("AulaCreada");
    assertThat(evento.datos())
        .containsEntry("aulaId", AULA)
        .containsEntry("anioLectivo", 2026)
        .containsEntry("docenteId", aula().docenteId());
  }

  @Test
  void theClosedEventCarriesTheClassroomAndTheInstant() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.aulaCerrada(TENANT, AULA, AHORA);

    assertThat(evento.tipo()).isEqualTo("AulaCerrada");
    assertThat(evento.ocurridoEn()).isEqualTo(AHORA);
    assertThat(evento.datos())
        .containsEntry("aulaId", AULA)
        .containsEntry("cerradaEn", AHORA.toString());
  }

  @Test
  void theEnrolledEventCarriesTheStudentAndTheInstant() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.estudianteMatriculado(TENANT, AULA, ESTUDIANTE, AHORA);

    assertThat(evento.tipo()).isEqualTo("EstudianteMatriculado");
    assertThat(evento.agregadoId()).isEqualTo(AULA);
    assertThat(evento.datos())
        .containsEntry("estudianteId", ESTUDIANTE)
        .containsEntry("matriculadoEn", AHORA.toString())
        .doesNotContainKey("nombreVisible");
  }

  @Test
  void theWithdrawnEventCarriesTheStudentAndTheInstant() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento = eventos.estudianteRetirado(TENANT, AULA, ESTUDIANTE, AHORA);

    assertThat(evento.tipo()).isEqualTo("EstudianteRetirado");
    assertThat(evento.datos())
        .containsEntry("estudianteId", ESTUDIANTE)
        .containsEntry("retiradoEn", AHORA.toString());
  }

  @Test
  void theCorrelationOfTheRequestIsReusedWhenItExists() {
    when(ids.newId()).thenReturn(UUID.randomUUID());

    OutboxEvent evento =
        CorrelationContext.callWith("correlacion-1", () -> eventos.aulaCerrada(TENANT, aula()));

    assertThat(evento.correlationId()).isEqualTo("correlacion-1");
  }

  private static Aula aula() {
    return new Aula(
        AULA,
        2026,
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1"),
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1"),
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1"),
        "Matemáticas 2A",
        "MAT-2A",
        EstadoAula.ACTIVA,
        AHORA,
        AHORA);
  }
}
