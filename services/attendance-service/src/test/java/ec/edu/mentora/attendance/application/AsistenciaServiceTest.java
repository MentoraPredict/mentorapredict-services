package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EventosAsistenciaPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class AsistenciaServiceTest {

  private static final Instant SERVER_NOW = Instant.parse("2026-11-30T18:30:00Z");
  private static final UUID TENANT_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID SESSION_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID CLASSROOM_ID = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID STUDENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final UUID TEACHER_ID = UUID.fromString("00000000-0000-4000-8000-000000000005");
  private static final UUID RECORD_ID = UUID.fromString("00000000-0000-4000-8000-000000000006");
  private static final UUID EVENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000007");
  private static final LocalDate DATE = LocalDate.parse("2026-11-30");

  private final AsistenciaRepositoryPort repository = mock(AsistenciaRepositoryPort.class);
  private final EventosAsistenciaPort events = mock(EventosAsistenciaPort.class);
  private final ContextoAsistencia contexto = mock(ContextoAsistencia.class);
  private final AutorizacionAsistencia autorizacion = mock(AutorizacionAsistencia.class);
  private final Actor teacher = new Actor(TEACHER_ID, TENANT_ID, Set.of(Role.TEACHER));

  private AsistenciaService service;

  @BeforeEach
  void setUp() {
    when(contexto.actor(TENANT_ID)).thenReturn(teacher);
    when(contexto.autorizacion()).thenReturn(autorizacion);
    when(contexto.now()).thenReturn(SERVER_NOW);
    service = new AsistenciaService(repository, events, contexto);
  }

  @Test
  void usesServerClockAndAuthorizesTheAssignedTeacherWhenOpeningASession() {
    when(contexto.newId()).thenReturn(SESSION_ID, EVENT_ID);
    when(repository.abrirSesion(any(SesionAsistencia.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    SesionAsistencia created = service.abrirSesion(TENANT_ID, CLASSROOM_ID, DATE);

    assertThat(created.abiertaEn()).isEqualTo(SERVER_NOW);
    verify(autorizacion).exigirDocenteDeAula(teacher, CLASSROOM_ID);
    verify(events)
        .publish(
            argThat(
                event ->
                    event.eventType().equals("SesionAbierta")
                        && event.occurredAt().equals(SERVER_NOW)));
    verify(events).audit(argThat(entry -> entry.action().equals("ATTENDANCE_SESSION_OPENED")));
  }

  @Test
  void recordsAttendanceInsideTheTenantOfTheActor() {
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(openSession());
    when(contexto.newId()).thenReturn(RECORD_ID, EVENT_ID);
    when(repository.registrar(any(RegistroAsistencia.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    RegistroAsistencia created =
        service.registrar(TENANT_ID, SESSION_ID, STUDENT_ID, EstadoAsistencia.PRESENTE);

    assertThat(created.registradaEn()).isEqualTo(SERVER_NOW);
    assertThat(created.tenantId()).isEqualTo(TENANT_ID);
    verify(autorizacion).exigirRegistroDeAsistencia(teacher, CLASSROOM_ID, STUDENT_ID);
    verify(repository).bloquearSesionAbierta(SESSION_ID);
    verify(events)
        .publish(
            argThat(
                event ->
                    event.eventType().equals("AsistenciaRegistrada")
                        && event.occurredAt().equals(SERVER_NOW)));
  }

  @Test
  void repeatedCloseEmitsTheClosedEventOnlyOnce() {
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(closedSession());
    when(repository.cerrarSesion(SESSION_ID, SERVER_NOW)).thenReturn(true, false);
    when(contexto.newId()).thenReturn(EVENT_ID);

    service.cerrarSesion(TENANT_ID, SESSION_ID);
    service.cerrarSesion(TENANT_ID, SESSION_ID);

    verify(events, times(1)).publish(argThat(event -> event.eventType().equals("SesionCerrada")));
    verify(events, times(1))
        .audit(argThat(entry -> entry.action().equals("ATTENDANCE_SESSION_CLOSED")));
  }

  @Test
  void listingDelegatesVisibilityAndAuditsWithoutStudentIdentifiers() {
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(openSession());
    RegistroAsistencia own =
        new RegistroAsistencia(
            RECORD_ID, TENANT_ID, SESSION_ID, STUDENT_ID, EstadoAsistencia.PRESENTE, SERVER_NOW);
    when(repository.listarPorSesion(SESSION_ID)).thenReturn(List.of(own));
    when(autorizacion.visibles(eq(teacher), any())).thenReturn(List.of(own));

    List<RegistroAsistencia> visible = service.listar(TENANT_ID, SESSION_ID);

    assertThat(visible).containsExactly(own);
    ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
    verify(events).audit(audit.capture());
    assertThat(audit.getValue().action()).isEqualTo("ATTENDANCE_LIST_READ");
    assertThat(audit.getValue().details()).doesNotContainKey("estudianteId");
  }

  @Test
  void aReplayedRecordWithTheSameKeyReturnsTheStoredRowWithoutEvent() {
    RegistroAsistencia stored = registro(EstadoAsistencia.PRESENTE);
    when(repository.buscarIdempotencia("clave-1", "record")).thenReturn(Optional.of(RECORD_ID));
    when(repository.buscarRegistroPorId(RECORD_ID)).thenReturn(Optional.of(stored));

    RegistroAsistencia resultado =
        service.registrar(
            TENANT_ID,
            new RegistroAsistenciaCommand(
                SESSION_ID, STUDENT_ID, EstadoAsistencia.ATRASO, "clave-1", null, null));

    assertThat(resultado).isEqualTo(stored);
    verify(repository, never()).registrar(any());
    verify(events, never()).publish(any());
  }

  @Test
  void correctionUsesTheExpectedVersionAndPublishesTheNewState() {
    RegistroAsistencia actual = registro(EstadoAsistencia.PRESENTE);
    RegistroAsistencia corregido = actual.corregido(EstadoAsistencia.ATRASO);
    when(repository.obtenerRegistro(RECORD_ID)).thenReturn(actual);
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(openSession());
    when(repository.corregir(any())).thenReturn(corregido);
    when(contexto.newId()).thenReturn(EVENT_ID);

    RegistroAsistencia resultado =
        service.corregir(
            TENANT_ID,
            new CorreccionAsistenciaCommand(RECORD_ID, EstadoAsistencia.ATRASO, 3L, null, null));

    assertThat(resultado.version()).isEqualTo(1L);
    verify(repository)
        .corregir(
            argThat(
                correccion ->
                    correccion.versionEsperada() == 3L
                        && correccion.nuevoEstado() == EstadoAsistencia.ATRASO));
    verify(events)
        .publish(
            argThat(
                event ->
                    event.eventType().equals("AsistenciaRegistrada")
                        && "ATRASO".equals(event.payload().get("estado"))));
  }

  @Test
  void aReplayedOfflineBatchNeverCreatesASecondRow() {
    UUID clientRecordId = UUID.fromString("00000000-0000-4000-8000-000000000008");
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(openSession());
    when(repository.registrarIdempotencia("lote-1", "sync", SESSION_ID, null)).thenReturn(false);
    when(repository.buscarRegistroPorId(clientRecordId)).thenReturn(Optional.empty());
    when(repository.buscarRegistroDeEstudiante(SESSION_ID, STUDENT_ID))
        .thenReturn(Optional.empty());

    ResultadoSincronizacion resultado =
        service.sincronizar(
            TENANT_ID,
            new SincronizacionCommand(
                SESSION_ID,
                "lote-1",
                List.of(
                    new SincronizacionCommand.ItemSincronizacion(
                        clientRecordId, STUDENT_ID, EstadoAsistencia.PRESENTE, null, null))));

    assertThat(resultado.replayed()).isTrue();
    assertThat(resultado.resultados())
        .singleElement()
        .extracting(ResultadoSincronizacion.ResultadoItem::estado)
        .isEqualTo(ResultadoSincronizacion.EstadoSincronizacion.CONFLICT);
    verify(repository, never()).registrarSincronizado(any());
  }

  @Test
  void theFirstOfflineBatchCreatesTheRecordWithTheClientIdentifier() {
    UUID clientRecordId = UUID.fromString("00000000-0000-4000-8000-000000000009");
    when(repository.obtenerSesion(SESSION_ID)).thenReturn(openSession());
    when(repository.registrarIdempotencia("lote-2", "sync", SESSION_ID, null)).thenReturn(true);
    when(repository.buscarRegistroPorId(clientRecordId)).thenReturn(Optional.empty());
    when(repository.buscarRegistroDeEstudiante(SESSION_ID, STUDENT_ID))
        .thenReturn(Optional.empty());
    when(repository.registrarSincronizado(any()))
        .thenAnswer(invocation -> invocation.getArgument(0));
    when(contexto.newId()).thenReturn(EVENT_ID);

    ResultadoSincronizacion resultado =
        service.sincronizar(
            TENANT_ID,
            new SincronizacionCommand(
                SESSION_ID,
                "lote-2",
                List.of(
                    new SincronizacionCommand.ItemSincronizacion(
                        clientRecordId, STUDENT_ID, EstadoAsistencia.PRESENTE, null, null))));

    assertThat(resultado.replayed()).isFalse();
    assertThat(resultado.resultados())
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.registroId()).isEqualTo(clientRecordId);
              assertThat(item.estado())
                  .isEqualTo(ResultadoSincronizacion.EstadoSincronizacion.CREATED);
            });
    verify(events)
        .publish(argThat(event -> "DISPOSITIVO_AUTORIZADO".equals(event.payload().get("origen"))));
  }

  private static RegistroAsistencia registro(EstadoAsistencia estado) {
    return new RegistroAsistencia(RECORD_ID, TENANT_ID, SESSION_ID, STUDENT_ID, estado, SERVER_NOW);
  }

  private static SesionAsistencia openSession() {
    return new SesionAsistencia(
        SESSION_ID,
        TENANT_ID,
        CLASSROOM_ID,
        DATE,
        SesionAsistencia.EstadoSesion.ABIERTA,
        SERVER_NOW.minusSeconds(3600),
        null);
  }

  private static SesionAsistencia closedSession() {
    return new SesionAsistencia(
        SESSION_ID,
        TENANT_ID,
        CLASSROOM_ID,
        DATE,
        SesionAsistencia.EstadoSesion.CERRADA,
        SERVER_NOW.minusSeconds(3600),
        SERVER_NOW);
  }
}
