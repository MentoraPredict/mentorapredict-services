package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort;
import ec.edu.mentora.attendance.application.port.out.JustificationEventsPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class JustificationQueryServiceTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID RECORD = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final UUID SESSION = UUID.fromString("00000000-0000-4000-8000-000000000005");
  private static final UUID FIRST = UUID.fromString("00000000-0000-4000-8000-000000000006");
  private static final UUID SECOND = UUID.fromString("00000000-0000-4000-8000-000000000007");
  private static final UUID AULA = UUID.fromString("00000000-0000-4000-8000-000000000008");
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final String EVIDENCE_KEY =
      "tenants/" + TENANT + "/attendance/" + RECORD + "/evidence";
  private static final String REASON = "Medical appointment";

  private final AsistenciaRepositoryPort attendance = mock(AsistenciaRepositoryPort.class);
  private final ContextoAsistencia contexto = mock(ContextoAsistencia.class);
  private final AutorizacionAsistencia autorizacion = mock(AutorizacionAsistencia.class);
  private final EvidenceStoragePort storage = mock(EvidenceStoragePort.class);
  private final JustificationEventsPort events = mock(JustificationEventsPort.class);

  @BeforeEach
  void setUp() {
    when(contexto.autorizacion()).thenReturn(autorizacion);
    when(contexto.now()).thenReturn(NOW);
  }

  private JustificationService service() {
    return new JustificationService(attendance, contexto, storage, events);
  }

  @Test
  void aRepresentativeListsOnlyTheJustificationsTheyRequested() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.listarJustificaciones(any()))
        .thenReturn(List.of(listada(requested(ACTOR)), listada(requested(TENANT))));

    PaginaJustificaciones pagina =
        service().listar(TENANT, new ConsultaJustificacionesComando(null, null, 20, null));

    assertThat(pagina.justificaciones()).hasSize(2);
    assertThat(pagina.siguiente()).isEmpty();
    ArgumentCaptor<ConsultaJustificaciones> captor =
        ArgumentCaptor.forClass(ConsultaJustificaciones.class);
    verify(attendance).listarJustificaciones(captor.capture());
    assertThat(captor.getValue().representanteId()).isEqualTo(ACTOR);
    assertThat(captor.getValue().docenteId()).isNull();
    assertThat(captor.getValue().limite()).isEqualTo(21);
  }

  @Test
  void theListReturnsTheCursorOfTheLastItemOfThePage() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.listarJustificaciones(any()))
        .thenReturn(List.of(listada(requested(ACTOR)), listada(requested(ACTOR))));

    PaginaJustificaciones pagina =
        service().listar(TENANT, new ConsultaJustificacionesComando(null, null, 1, null));

    assertThat(pagina.justificaciones()).hasSize(1);
    assertThat(pagina.siguiente()).isEqualTo(NOW.minusSeconds(60).toEpochMilli() + ":" + FIRST);
  }

  @Test
  void theStateFilterIsForwardedToTheRepository() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.listarJustificaciones(any())).thenReturn(List.of());

    service()
        .listar(
            TENANT,
            new ConsultaJustificacionesComando(Justification.Status.REQUESTED, null, 20, null));

    ArgumentCaptor<ConsultaJustificaciones> captor =
        ArgumentCaptor.forClass(ConsultaJustificaciones.class);
    verify(attendance).listarJustificaciones(captor.capture());
    assertThat(captor.getValue().estado()).isEqualTo(Justification.Status.REQUESTED);
  }

  @Test
  void anActorWithoutARelatedRoleCannotListJustifications() {
    givenActor(Role.STUDENT);

    assertThatThrownBy(
            () ->
                service().listar(TENANT, new ConsultaJustificacionesComando(null, null, 20, null)))
        .isInstanceOf(SecurityException.class);
    verify(attendance, never()).listarJustificaciones(any());
  }

  @Test
  void anIdempotencyKeyReplayReturnsTheOriginalJustification() {
    givenActor(Role.REPRESENTATIVE);
    Justification original = requested(ACTOR);
    when(attendance.findJustificationByIdempotencyKey("key-1")).thenReturn(Optional.of(original));

    Justification result = service().request(TENANT, RECORD, REASON, EVIDENCE_KEY, null, "key-1");

    assertThat(result).isSameAs(original);
    verify(attendance, never()).createJustification(any(Justification.class));
    verify(storage, never()).inspect(any());
  }

  @Test
  void anIdempotencyKeyOfAnotherActorIsRejected() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.findJustificationByIdempotencyKey("key-1"))
        .thenReturn(Optional.of(requested(STUDENT)));

    assertThatThrownBy(() -> service().request(TENANT, RECORD, REASON, EVIDENCE_KEY, null, "key-1"))
        .isInstanceOf(SecurityException.class);
    verify(attendance, never()).createJustification(any(Justification.class));
  }

  @Test
  void fileServiceEvidenceSkipsThePrivateBucketCheck() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    when(contexto.newId()).thenReturn(FIRST, SECOND);
    when(attendance.createJustification(any(Justification.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    Justification created = service().request(TENANT, RECORD, REASON, null, "archivo-1", null);

    assertThat(created.evidenceFileId()).isEqualTo("archivo-1");
    assertThat(created.evidenceObjectKey()).isNull();
    verify(storage, never()).inspect(any());
  }

  private Actor givenActor(Role role) {
    Actor actor = new Actor(ACTOR, TENANT, Set.of(role));
    when(contexto.actor(any())).thenReturn(actor);
    return actor;
  }

  private static JustificacionListada listada(Justification justification) {
    return new JustificacionListada(justification, STUDENT, AULA);
  }

  private static Justification requested(UUID representativeId) {
    return new Justification(
        FIRST,
        TENANT,
        RECORD,
        representativeId,
        REASON,
        EVIDENCE_KEY,
        Justification.Status.REQUESTED,
        NOW.minusSeconds(60),
        null,
        null,
        null);
  }

  private static RegistroAsistencia attendanceRecord() {
    return new RegistroAsistencia(
        RECORD,
        TENANT,
        SESSION,
        STUDENT,
        EstadoAsistencia.FALTA_INJUSTIFICADA,
        NOW.minusSeconds(3600));
  }
}
