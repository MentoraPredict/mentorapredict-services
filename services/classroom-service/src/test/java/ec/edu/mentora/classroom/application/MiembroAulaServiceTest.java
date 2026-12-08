package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.classroom.domain.EstadoMiembro;
import ec.edu.mentora.classroom.domain.MiembroAula;
import ec.edu.mentora.classroom.domain.RolMiembro;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Enrolment, withdrawal and listing of the members of a classroom. */
@SuppressWarnings("NullAway") // The nullable display name is part of the contract.
class MiembroAulaServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID AULA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID OTRO_DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID ADMINISTRADOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a2");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID REPRESENTANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AulaRepository aulas = mock(AulaRepository.class);
  private final MiembroAulaRepository miembros = mock(MiembroAulaRepository.class);
  private final EventoOutboxPort outbox = mock(EventoOutboxPort.class);
  private final EventosAula eventos = mock(EventosAula.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final MiembroAulaService servicio =
      new MiembroAulaService(aulas, miembros, outbox, eventos, new AutorizacionAula(), reloj);

  @BeforeEach
  void prepararReloj() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(eventos.estudianteMatriculado(any(), any(), any(), any())).thenReturn(evento());
    when(eventos.estudianteRetirado(any(), any(), any(), any())).thenReturn(evento());
  }

  @Test
  void enrollingANewStudentChangesTheRowAndEmitsOneEvent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.matricular(any())).thenReturn(true);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.of(activo()));

    ResultadoMiembro resultado =
        servicio.matricular(AULA, ESTUDIANTE, "Ana", actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.creado()).isTrue();
    assertThat(resultado.miembro().estado()).isEqualTo(EstadoMiembro.ACTIVO);
    verify(outbox).guardar(any());
  }

  @Test
  void enrollingAnActiveStudentReturnsItWithoutASecondEvent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.matricular(any())).thenReturn(false);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.of(activo()));

    ResultadoMiembro resultado =
        servicio.matricular(AULA, ESTUDIANTE, null, actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.creado()).isFalse();
    verify(outbox, never()).guardar(any());
  }

  @Test
  void aClosedClassroomRejectsEnrolment() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ARCHIVADA)));

    assertThatThrownBy(
            () -> servicio.matricular(AULA, ESTUDIANTE, null, actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(ConflictException.class)
        .hasMessageContaining("closed classroom");
    verify(miembros, never()).matricular(any());
  }

  @Test
  void anotherTeacherCannotEnrollAStudent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));

    assertThatThrownBy(
            () -> servicio.matricular(AULA, ESTUDIANTE, null, actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void anAdministratorCanEnrollAStudent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.matricular(any())).thenReturn(true);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.of(activo()));

    assertThat(
            servicio
                .matricular(AULA, ESTUDIANTE, null, actor(ADMINISTRADOR, Rol.ADMINISTRADOR))
                .creado())
        .isTrue();
  }

  @Test
  void withdrawingAnActiveStudentEmitsOneEvent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.retirar(AULA, ESTUDIANTE, AHORA)).thenReturn(true);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.of(retirado()));

    MiembroAula resultado = servicio.retirar(AULA, ESTUDIANTE, actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.estado()).isEqualTo(EstadoMiembro.RETIRADO);
    verify(outbox).guardar(any());
  }

  @Test
  void withdrawingAWithdrawnStudentEmitsNoSecondEvent() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.retirar(AULA, ESTUDIANTE, AHORA)).thenReturn(false);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.of(retirado()));

    assertThat(servicio.retirar(AULA, ESTUDIANTE, actor(DOCENTE, Rol.DOCENTE)).estaActivo())
        .isFalse();
    verify(outbox, never()).guardar(any());
  }

  @Test
  void aMissingMemberCannotBeWithdrawn() {
    when(aulas.findByIdForUpdate(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.retirar(AULA, ESTUDIANTE, AHORA)).thenReturn(false);
    when(miembros.find(AULA, ESTUDIANTE)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> servicio.retirar(AULA, ESTUDIANTE, actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void aClosedClassroomStillListsItsMembers() {
    when(aulas.findById(AULA)).thenReturn(Optional.of(aula(EstadoAula.ARCHIVADA)));
    when(miembros.listarActivos(AULA)).thenReturn(List.of(activo()));

    assertThat(servicio.listar(AULA, actor(DOCENTE, Rol.DOCENTE))).hasSize(1);
  }

  @Test
  void aRepresentativeCanListTheMembers() {
    when(aulas.findById(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));
    when(miembros.esRepresentanteDeMiembro(AULA, REPRESENTANTE)).thenReturn(true);
    when(miembros.listarActivos(AULA)).thenReturn(List.of(activo()));

    assertThat(servicio.listar(AULA, actor(REPRESENTANTE, Rol.REPRESENTANTE))).hasSize(1);
  }

  @Test
  void anUnrelatedStudentCannotListTheMembers() {
    when(aulas.findById(AULA)).thenReturn(Optional.of(aula(EstadoAula.ACTIVA)));

    assertThatThrownBy(() -> servicio.listar(AULA, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  private static Actor actor(UUID id, Rol... roles) {
    return new Actor(id, TENANT, Set.of(roles));
  }

  private static Aula aula(EstadoAula estado) {
    return new Aula(
        AULA,
        2026,
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000c2"),
        UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1"),
        DOCENTE,
        "Matemáticas 2A",
        "MAT-2A",
        estado,
        AHORA,
        AHORA);
  }

  private static MiembroAula activo() {
    return new MiembroAula(
        AULA, ESTUDIANTE, RolMiembro.ESTUDIANTE, EstadoMiembro.ACTIVO, "Ana", AHORA, null);
  }

  private static MiembroAula retirado() {
    return new MiembroAula(
        AULA, ESTUDIANTE, RolMiembro.ESTUDIANTE, EstadoMiembro.RETIRADO, "Ana", AHORA, AHORA);
  }

  private static OutboxEvent evento() {
    return new OutboxEvent(
        TENANT,
        UUID.randomUUID(),
        "Aula",
        AULA,
        "EstudianteMatriculado",
        "correlacion",
        AHORA,
        Map.of("aulaId", AULA));
  }
}
