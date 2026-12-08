package ec.edu.mentora.classroom.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.classroom.application.port.in.CrearAulaCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.application.port.out.MiembroAulaRepository;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Use cases of the classroom: creation, reading, listing and closure. */
@SuppressWarnings("NullAway") // The nullable teacher of the command is part of the contract.
class AulaServiceTest {

  private static final UUID TENANT = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e1");
  private static final UUID OTRO_DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000e2");
  private static final UUID ADMINISTRADOR = UUID.fromString("0190f2b4-0000-7000-8000-0000000000a1");
  private static final UUID ESTUDIANTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000b1");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-0000000000c1");
  private static final UUID ASIGNATURA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000d1");
  private static final UUID NUEVA = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f1");
  private static final UUID EXISTENTE = UUID.fromString("0190f2b4-0000-7000-8000-0000000000f2");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:00:00Z");

  private final AulaRepository aulas = mock(AulaRepository.class);
  private final MiembroAulaRepository miembros = mock(MiembroAulaRepository.class);
  private final IdempotenciaRepository idempotencia = mock(IdempotenciaRepository.class);
  private final EventoOutboxPort outbox = mock(EventoOutboxPort.class);
  private final EventosAula eventos = mock(EventosAula.class);
  private final ClockProvider reloj = mock(ClockProvider.class);
  private final IdGenerator ids = mock(IdGenerator.class);
  private final AutorizacionAula autorizacion = new AutorizacionAula();
  private final AulaService servicio =
      new AulaService(aulas, miembros, idempotencia, outbox, eventos, autorizacion, reloj, ids);

  @BeforeEach
  void prepararReloj() {
    when(reloj.clock()).thenReturn(Clock.fixed(AHORA, ZoneOffset.UTC));
    when(eventos.aulaCreada(any(), any())).thenReturn(evento());
    when(eventos.aulaCerrada(any(), any(Aula.class))).thenReturn(evento());
  }

  @Test
  void aTeacherCreatesTheClassroomAndItsEvent() {
    when(aulas.findByNaturalKey(2026, PARALELO, ASIGNATURA)).thenReturn(Optional.empty());
    when(idempotencia.reservar("clave-1", "crear-aula", NUEVA)).thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVA);

    ResultadoAula resultado = servicio.crear(comando(null), "clave-1", actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.creada()).isTrue();
    assertThat(resultado.aula().id()).isEqualTo(NUEVA);
    assertThat(resultado.aula().docenteId()).isEqualTo(DOCENTE);
    assertThat(resultado.aula().estado()).isEqualTo(EstadoAula.ACTIVA);
    verify(aulas).save(resultado.aula());
    verify(outbox).guardar(any());
  }

  @Test
  void anAdministratorChoosesTheTitularTeacher() {
    when(aulas.findByNaturalKey(2026, PARALELO, ASIGNATURA)).thenReturn(Optional.empty());
    when(idempotencia.reservar(any(), any(), any())).thenReturn(Optional.empty());
    when(ids.newId()).thenReturn(NUEVA);

    ResultadoAula resultado =
        servicio.crear(comando(DOCENTE), "clave-1", actor(ADMINISTRADOR, Rol.ADMINISTRADOR));

    assertThat(resultado.aula().docenteId()).isEqualTo(DOCENTE);
  }

  @Test
  void anAdministratorMustChooseTheTitularTeacher() {
    assertThatThrownBy(
            () -> servicio.crear(comando(null), "clave-1", actor(ADMINISTRADOR, Rol.ADMINISTRADOR)))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("titular teacher");
  }

  @Test
  void aTeacherCannotCreateAClassroomForAnotherTeacher() {
    assertThatThrownBy(
            () -> servicio.crear(comando(OTRO_DOCENTE), "clave-1", actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aStudentCannotCreateAClassroom() {
    assertThatThrownBy(
            () -> servicio.crear(comando(null), "clave-1", actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aRepeatedKeyReturnsTheStoredClassroomAndEmitsNoSecondEvent() {
    Aula existente = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findByNaturalKey(2026, PARALELO, ASIGNATURA)).thenReturn(Optional.empty());
    when(idempotencia.reservar("clave-1", "crear-aula", NUEVA)).thenReturn(Optional.of(EXISTENTE));
    when(ids.newId()).thenReturn(NUEVA);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(existente));

    ResultadoAula resultado = servicio.crear(comando(null), "clave-1", actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.creada()).isFalse();
    assertThat(resultado.aula()).isEqualTo(existente);
    verify(aulas, never()).save(any());
    verify(outbox, never()).guardar(any());
  }

  @Test
  void theNaturalKeyReturnsTheExistingClassroomWithoutASecondEvent() {
    Aula existente = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findByNaturalKey(2026, PARALELO, ASIGNATURA)).thenReturn(Optional.of(existente));

    ResultadoAula resultado =
        servicio.crear(comando(null), "otra-clave", actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.creada()).isFalse();
    assertThat(resultado.aula()).isEqualTo(existente);
    verify(aulas, never()).save(any());
    verify(outbox, never()).guardar(any());
  }

  @Test
  void aBlankKeyIsRejected() {
    assertThatThrownBy(() -> servicio.crear(comando(null), " ", actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(ValidationException.class)
        .hasMessageContaining("Idempotency-Key");
  }

  @Test
  void aMissingClassroomCannotBeRead() {
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> servicio.obtener(EXISTENTE, actor(DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void anActiveMemberCanReadTheClassroom() {
    Aula existente = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(existente));
    when(miembros.esMiembroActivo(EXISTENTE, ESTUDIANTE)).thenReturn(true);

    assertThat(servicio.obtener(EXISTENTE, actor(ESTUDIANTE, Rol.ESTUDIANTE))).isEqualTo(existente);
  }

  @Test
  void aRepresentativeCanReadTheClassroom() {
    Aula existente = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(existente));
    when(miembros.esRepresentanteDeMiembro(EXISTENTE, ESTUDIANTE)).thenReturn(true);

    assertThat(servicio.obtener(EXISTENTE, actor(ESTUDIANTE, Rol.REPRESENTANTE)))
        .isEqualTo(existente);
  }

  @Test
  void anUnrelatedStudentCannotReadTheClassroom() {
    Aula existente = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(existente));

    assertThatThrownBy(() -> servicio.obtener(EXISTENTE, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void aStudentCannotListClassrooms() {
    assertThatThrownBy(() -> servicio.listar(null, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void anAdministratorListsEveryClassroomOfTheInstitution() {
    servicio.listar(2026, actor(ADMINISTRADOR, Rol.ADMINISTRADOR));

    verify(aulas).listar(eq(2026), isNull());
  }

  @Test
  void aTeacherListsOnlyItsOwnClassrooms() {
    servicio.listar(2026, actor(DOCENTE, Rol.DOCENTE));

    verify(aulas).listar(2026, DOCENTE);
  }

  @Test
  void closingAnActiveClassroomChangesItAndEmitsOneEvent() {
    Aula activa = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    Aula cerrada = aula(EXISTENTE, DOCENTE, EstadoAula.ARCHIVADA);
    when(aulas.findByIdForUpdate(EXISTENTE)).thenReturn(Optional.of(activa));
    when(aulas.cerrar(EXISTENTE, AHORA)).thenReturn(true);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(cerrada));

    Aula resultado = servicio.cerrar(EXISTENTE, actor(DOCENTE, Rol.DOCENTE));

    assertThat(resultado.estaCerrada()).isTrue();
    verify(outbox).guardar(any());
  }

  @Test
  void closingAClosedClassroomEmitsNoSecondEvent() {
    Aula cerrada = aula(EXISTENTE, DOCENTE, EstadoAula.ARCHIVADA);
    when(aulas.findByIdForUpdate(EXISTENTE)).thenReturn(Optional.of(cerrada));
    when(aulas.cerrar(EXISTENTE, AHORA)).thenReturn(false);
    when(aulas.findById(EXISTENTE)).thenReturn(Optional.of(cerrada));

    assertThat(servicio.cerrar(EXISTENTE, actor(DOCENTE, Rol.DOCENTE))).isEqualTo(cerrada);
    verify(outbox, never()).guardar(any());
  }

  @Test
  void anotherTeacherCannotCloseTheClassroom() {
    Aula activa = aula(EXISTENTE, DOCENTE, EstadoAula.ACTIVA);
    when(aulas.findByIdForUpdate(EXISTENTE)).thenReturn(Optional.of(activa));

    assertThatThrownBy(() -> servicio.cerrar(EXISTENTE, actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
    verify(aulas, never()).cerrar(any(), any());
  }

  @Test
  void theActorRecordKeepsItsRolesAndRecognisesAnAdministrator() {
    Actor actor = actor(ADMINISTRADOR, Rol.ADMINISTRADOR, Rol.DOCENTE);

    assertThat(actor.tiene(Rol.DOCENTE)).isTrue();
    assertThat(actor.tiene(Rol.ESTUDIANTE)).isFalse();
    assertThat(actor.esAdministrador()).isTrue();
  }

  private static Actor actor(UUID id, Rol... roles) {
    return new Actor(id, TENANT, Set.of(roles));
  }

  private static CrearAulaCommand comando(UUID docenteId) {
    return new CrearAulaCommand(2026, PARALELO, ASIGNATURA, docenteId, "Matemáticas 2A", "MAT-2A");
  }

  private static Aula aula(UUID id, UUID docenteId, EstadoAula estado) {
    return new Aula(
        id,
        2026,
        PARALELO,
        ASIGNATURA,
        docenteId,
        "Matemáticas 2A",
        "MAT-2A",
        estado,
        AHORA,
        AHORA);
  }

  private static OutboxEvent evento() {
    return new OutboxEvent(
        TENANT,
        UUID.randomUUID(),
        "Aula",
        EXISTENTE,
        "AulaCreada",
        "correlacion",
        AHORA,
        Map.of("aulaId", EXISTENTE));
  }
}
