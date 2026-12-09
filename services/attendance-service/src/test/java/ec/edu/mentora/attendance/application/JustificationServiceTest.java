package ec.edu.mentora.attendance.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.DownloadGrant;
import ec.edu.mentora.attendance.application.port.out.JustificationEventsPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.JustificationDecision;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
class JustificationServiceTest {
  private static final UUID TENANT = UUID.fromString("00000000-0000-4000-8000-000000000001");
  private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final UUID STUDENT = UUID.fromString("00000000-0000-4000-8000-000000000003");
  private static final UUID RECORD = UUID.fromString("00000000-0000-4000-8000-000000000004");
  private static final UUID SESSION = UUID.fromString("00000000-0000-4000-8000-000000000005");
  private static final UUID JUSTIFICATION = UUID.fromString("00000000-0000-4000-8000-000000000006");
  private static final UUID EVENT = UUID.fromString("00000000-0000-4000-8000-000000000007");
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
  }

  private JustificationService service() {
    return new JustificationService(attendance, contexto, storage, events);
  }

  @Test
  void representativeCannotRequestForAStudentTheyDoNotRepresent() {
    Actor actor = givenActor(Role.REPRESENTATIVE);
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    doThrow(new SecurityException("not represented"))
        .when(autorizacion)
        .exigirRepresentanteDe(actor, STUDENT);

    assertThatThrownBy(() -> service().request(TENANT, RECORD, REASON, EVIDENCE_KEY))
        .isInstanceOf(SecurityException.class);

    verify(storage, never()).inspect(EVIDENCE_KEY);
  }

  @Test
  void requestRequiresBothReasonAndEvidence() {
    assertThatThrownBy(() -> service().request(TENANT, RECORD, " ", EVIDENCE_KEY))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service().request(TENANT, RECORD, REASON, " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejectsEvidenceThatHasNotBeenUploadedToS3() {
    givenActor(Role.REPRESENTATIVE);
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    when(storage.inspect(EVIDENCE_KEY))
        .thenReturn(new EvidenceStoragePort.EvidenceMetadata(false, null, 0));

    assertThatThrownBy(() -> service().request(TENANT, RECORD, REASON, EVIDENCE_KEY))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void representativeCanSubmitAJustificationAndEmitsAuditAndOutboxEvent() {
    givenActor(Role.REPRESENTATIVE);
    when(contexto.now()).thenReturn(NOW);
    when(contexto.newId()).thenReturn(JUSTIFICATION, EVENT);
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    when(storage.inspect(EVIDENCE_KEY))
        .thenReturn(new EvidenceStoragePort.EvidenceMetadata(true, "application/pdf", 1024));
    Justification expected =
        new Justification(
            JUSTIFICATION,
            TENANT,
            RECORD,
            ACTOR,
            REASON,
            EVIDENCE_KEY,
            Justification.Status.REQUESTED,
            NOW,
            null,
            null,
            null);
    when(attendance.createJustification(any(Justification.class))).thenReturn(expected);

    Justification created = service().request(TENANT, RECORD, REASON, EVIDENCE_KEY);

    assertThat(created).isEqualTo(expected);
    verify(attendance).createJustification(expected);
    ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
    verify(events).audit(audit.capture());
    assertThat(audit.getValue().action()).isEqualTo("JUSTIFICATION_REQUESTED");
    ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
    verify(events).publish(event.capture());
    assertThat(event.getValue().eventType()).isEqualTo("JustificacionSolicitada");
  }

  @Test
  void teacherApprovalUpdatesAttendanceAndEmitsDecisionOnce() {
    givenActor(Role.TEACHER);
    givenJustificationContext();
    when(contexto.now()).thenReturn(NOW);
    when(contexto.newId()).thenReturn(EVENT);
    Justification requested = requestedJustification();
    Justification approved = decidedJustification(Justification.Status.APPROVED, null);
    when(attendance.findJustificationById(JUSTIFICATION)).thenReturn(requested, approved);
    when(attendance.decideJustificationIfRequested(
            eq(JUSTIFICATION), any(JustificationDecision.class)))
        .thenReturn(true);
    when(attendance.markAsJustified(RECORD)).thenReturn(true);

    Justification result = service().approve(TENANT, JUSTIFICATION);

    assertThat(result.status()).isEqualTo(Justification.Status.APPROVED);
    verify(attendance).markAsJustified(RECORD);
    ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
    verify(events).publish(event.capture());
    assertThat(event.getValue().eventType()).isEqualTo("JustificacionAprobada");
  }

  @Test
  void repeatedApprovalDoesNotEmitAnotherDecisionEvent() {
    givenActor(Role.TEACHER);
    givenJustificationContext();
    Justification approved = decidedJustification(Justification.Status.APPROVED, null);
    when(attendance.findJustificationById(JUSTIFICATION)).thenReturn(approved);

    Justification result = service().approve(TENANT, JUSTIFICATION);

    assertThat(result).isSameAs(approved);
    verify(attendance, never())
        .decideJustificationIfRequested(eq(JUSTIFICATION), any(JustificationDecision.class));
    verify(events, never()).publish(any(OutboxEvent.class));
    verify(events, never()).audit(any(AuditEntry.class));
  }

  @Test
  void teacherCanRejectAndTheRejectionIsAuditedAndPublished() {
    givenActor(Role.TEACHER);
    givenJustificationContext();
    when(contexto.now()).thenReturn(NOW);
    when(contexto.newId()).thenReturn(EVENT);
    Justification requested = requestedJustification();
    Justification rejected =
        decidedJustification(Justification.Status.REJECTED, "Unreadable evidence");
    when(attendance.findJustificationById(JUSTIFICATION)).thenReturn(requested, rejected);
    when(attendance.decideJustificationIfRequested(
            eq(JUSTIFICATION), any(JustificationDecision.class)))
        .thenReturn(true);

    Justification result = service().reject(TENANT, JUSTIFICATION, "Unreadable evidence");

    assertThat(result.status()).isEqualTo(Justification.Status.REJECTED);
    verify(attendance, never()).markAsJustified(RECORD);
    ArgumentCaptor<OutboxEvent> event = ArgumentCaptor.forClass(OutboxEvent.class);
    verify(events).publish(event.capture());
    assertThat(event.getValue().eventType()).isEqualTo("JustificacionRechazada");
  }

  @Test
  void teacherNotAssignedToTheClassroomCannotDecide() {
    Actor teacher = givenActor(Role.TEACHER);
    givenJustificationContext();
    doThrow(new SecurityException("not assigned")).when(autorizacion).exigirDecision(teacher, AULA);

    assertThatThrownBy(() -> service().approve(TENANT, JUSTIFICATION))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void teacherCannotRequestAnEvidenceUploadUrl() {
    Actor teacher = givenActor(Role.TEACHER);
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    doThrow(new SecurityException("not a representative"))
        .when(autorizacion)
        .exigirRepresentanteDe(teacher, STUDENT);

    assertThatThrownBy(
            () -> service().createEvidenceUploadGrant(TENANT, RECORD, "application/pdf", 512))
        .isInstanceOf(SecurityException.class);
  }

  @Test
  void issuingAnEvidenceDownloadUrlCreatesAnAuditRecord() {
    givenActor(Role.TEACHER);
    givenJustificationContext();
    when(attendance.findJustificationById(JUSTIFICATION)).thenReturn(requestedJustification());
    DownloadGrant grant = new DownloadGrant("https://example.test/signed", NOW.plusSeconds(600));
    when(storage.createDownloadGrant(EVIDENCE_KEY)).thenReturn(grant);
    when(contexto.now()).thenReturn(NOW);

    assertThat(service().createEvidenceDownloadGrant(TENANT, JUSTIFICATION)).isEqualTo(grant);

    ArgumentCaptor<AuditEntry> audit = ArgumentCaptor.forClass(AuditEntry.class);
    verify(events).audit(audit.capture());
    assertThat(audit.getValue().action()).isEqualTo("EVIDENCE_DOWNLOAD_URL_ISSUED");
    verify(events, never()).publish(any(OutboxEvent.class));
  }

  private Actor givenActor(Role role) {
    Actor actor = new Actor(ACTOR, TENANT, Set.of(role));
    when(contexto.actor(any())).thenReturn(actor);
    return actor;
  }

  private void givenJustificationContext() {
    when(attendance.findJustificationById(JUSTIFICATION)).thenReturn(requestedJustification());
    when(attendance.obtenerRegistro(RECORD)).thenReturn(attendanceRecord());
    when(attendance.obtenerSesion(SESSION)).thenReturn(openSession());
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

  private static SesionAsistencia openSession() {
    return new SesionAsistencia(
        SESSION,
        TENANT,
        AULA,
        LocalDate.parse("2026-12-01"),
        SesionAsistencia.EstadoSesion.ABIERTA,
        NOW.minusSeconds(7200),
        null);
  }

  private static Justification requestedJustification() {
    return new Justification(
        JUSTIFICATION,
        TENANT,
        RECORD,
        ACTOR,
        REASON,
        EVIDENCE_KEY,
        Justification.Status.REQUESTED,
        NOW.minusSeconds(60),
        null,
        null,
        null);
  }

  private static Justification decidedJustification(
      Justification.Status status, @Nullable String rejectionReason) {
    return new Justification(
        JUSTIFICATION,
        TENANT,
        RECORD,
        ACTOR,
        REASON,
        EVIDENCE_KEY,
        status,
        NOW.minusSeconds(60),
        ACTOR,
        NOW,
        rejectionReason);
  }
}
