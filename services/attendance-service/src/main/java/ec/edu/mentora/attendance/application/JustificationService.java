package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.DownloadGrant;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.UploadGrant;
import ec.edu.mentora.attendance.application.port.out.JustificationContextPort;
import ec.edu.mentora.attendance.application.port.out.JustificationEventsPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.JustificationDecision;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class JustificationService {
  private static final long MAX_BYTES = 10 * 1024 * 1024;
  private final AsistenciaRepositoryPort repository;
  private final JustificationContextPort context;
  private final EvidenceStoragePort storage;
  private final JustificationEventsPort events;

  public JustificationService(
      AsistenciaRepositoryPort repository,
      JustificationContextPort context,
      EvidenceStoragePort storage,
      JustificationEventsPort events) {
    this.repository = repository;
    this.context = context;
    this.storage = storage;
    this.events = events;
  }

  @Transactional
  public UploadGrant createEvidenceUploadGrant(
      UUID tenantId, UUID recordId, String contentType, long size) {
    Actor actor = requireActor(tenantId, Role.REPRESENTATIVE);
    validateContentType(contentType);
    if (size <= 0 || size > MAX_BYTES) {
      throw new IllegalArgumentException("Evidence must be 1 byte to 10 MiB");
    }
    RegistroAsistencia record = repository.obtenerRegistro(recordId);
    requireRepresented(actor, record.estudianteId());
    requireUnjustifiedAbsence(record);
    String key = "tenants/" + tenantId + "/attendance/" + recordId + "/" + context.newId();
    UploadGrant grant = storage.createUploadGrant(key, contentType, size);
    events.audit(
        new AuditEntry(
            tenantId,
            actor.actorId(),
            null,
            "EVIDENCE_UPLOAD_URL_ISSUED",
            context.now(),
            Map.of("attendanceRecordId", recordId, "objectKey", key)));
    return grant;
  }

  @Transactional
  public Justification request(UUID tenantId, UUID recordId, String reason, String evidenceKey) {
    Actor actor = requireActor(tenantId, Role.REPRESENTATIVE);
    validateSubmission(reason, evidenceKey);
    requireEligibleRecord(actor, recordId);
    validateUploadedEvidence(tenantId, recordId, evidenceKey);
    return persistRequest(
        new SubmissionContext(tenantId, recordId, actor, reason.trim(), evidenceKey));
  }

  private static void validateSubmission(String reason, String evidenceKey) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("A reason is required");
    }
    if (evidenceKey == null || evidenceKey.isBlank()) {
      throw new IllegalArgumentException("Evidence is required");
    }
  }

  private void requireEligibleRecord(Actor actor, UUID recordId) {
    RegistroAsistencia record = repository.obtenerRegistro(recordId);
    requireRepresented(actor, record.estudianteId());
    requireUnjustifiedAbsence(record);
  }

  private void validateUploadedEvidence(UUID tenantId, UUID recordId, String evidenceKey) {
    String prefix = "tenants/" + tenantId + "/attendance/" + recordId + "/";
    if (!evidenceKey.startsWith(prefix)) {
      throw new IllegalArgumentException("Evidence key is not scoped to this record");
    }
    EvidenceStoragePort.EvidenceMetadata metadata = storage.inspect(evidenceKey);
    if (!metadata.exists()
        || metadata.contentLength() <= 0
        || metadata.contentLength() > MAX_BYTES) {
      throw new IllegalArgumentException("Uploaded evidence is missing or exceeds the size limit");
    }
    String contentType = metadata.contentType();
    if (contentType == null) {
      throw new IllegalArgumentException("Uploaded evidence must declare a content type");
    }
    validateContentType(contentType);
  }

  private Justification persistRequest(SubmissionContext submission) {
    Instant now = context.now();
    Justification draft =
        new Justification(
            context.newId(),
            submission.tenantId(),
            submission.recordId(),
            submission.actor().actorId(),
            submission.reason(),
            submission.evidenceKey(),
            Justification.Status.REQUESTED,
            now,
            null,
            null,
            null);
    Justification saved = repository.createJustification(draft);
    publishRequestEvents(submission, saved, now);
    return saved;
  }

  private void publishRequestEvents(
      SubmissionContext submission, Justification saved, Instant now) {
    events.audit(
        new AuditEntry(
            submission.tenantId(),
            submission.actor().actorId(),
            saved.id(),
            "JUSTIFICATION_REQUESTED",
            now,
            Map.of("attendanceRecordId", submission.recordId())));
    events.publish(
        new OutboxEvent(
            submission.tenantId(),
            context.newId(),
            "AttendanceJustification",
            saved.id(),
            "JustificacionSolicitada",
            now,
            Map.of(
                "justificationId", saved.id(),
                "attendanceRecordId", submission.recordId(),
                "representativeId", submission.actor().actorId(),
                "evidenceObjectKey", submission.evidenceKey(),
                "requestedAt", now.toEpochMilli())));
  }

  @Transactional
  public Justification approve(UUID tenantId, UUID id) {
    return decide(tenantId, id, Justification.Status.APPROVED, Optional.empty());
  }

  @Transactional
  public Justification reject(UUID tenantId, UUID id, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("A rejection reason is required");
    }
    return decide(tenantId, id, Justification.Status.REJECTED, Optional.of(reason.trim()));
  }

  @Transactional(readOnly = true)
  public Justification get(UUID tenantId, UUID id) {
    Actor actor = requireAnyRole(tenantId);
    Justification item = repository.findJustificationById(id);
    requireAccess(actor, item);
    return item;
  }

  @Transactional
  public DownloadGrant createEvidenceDownloadGrant(UUID tenantId, UUID id) {
    Actor actor = requireAnyRole(tenantId);
    Justification item = repository.findJustificationById(id);
    requireAccess(actor, item);
    DownloadGrant grant = storage.createDownloadGrant(item.evidenceObjectKey());
    Instant now = context.now();
    events.audit(
        new AuditEntry(
            tenantId,
            actor.actorId(),
            id,
            "EVIDENCE_DOWNLOAD_URL_ISSUED",
            now,
            Map.of("attendanceRecordId", item.attendanceRecordId())));
    return grant;
  }

  private Justification decide(
      UUID tenantId, UUID id, Justification.Status target, Optional<String> rejectionReason) {
    Actor actor = requireReviewer(tenantId);
    Justification current = repository.findJustificationById(id);
    if (current.status() == target) {
      return current;
    }
    ensurePending(current);
    Instant now = context.now();
    JustificationDecision decision =
        new JustificationDecision(actor.actorId(), target, now, rejectionReason);
    if (!repository.decideJustificationIfRequested(id, decision)) {
      return resolveConcurrentDecision(id, target);
    }
    applyApproval(target, current.attendanceRecordId());
    publishDecision(new DecisionContext(tenantId, actor, current, target, rejectionReason, now));
    return repository.findJustificationById(id);
  }

  private static void ensurePending(Justification current) {
    if (current.status() != Justification.Status.REQUESTED) {
      throw new ConflictoAsistenciaException("The justification has already been decided");
    }
  }

  private Justification resolveConcurrentDecision(UUID id, Justification.Status target) {
    Justification latest = repository.findJustificationById(id);
    if (latest.status() == target) {
      return latest;
    }
    throw new ConflictoAsistenciaException("The justification has already been decided");
  }

  private void applyApproval(Justification.Status target, UUID attendanceRecordId) {
    if (target == Justification.Status.APPROVED
        && !repository.markAsJustified(attendanceRecordId)) {
      throw new ConflictoAsistenciaException(
          "The attendance record is no longer an unjustified absence");
    }
  }

  private void publishDecision(DecisionContext decision) {
    String eventType =
        decision.target() == Justification.Status.APPROVED
            ? "JustificacionAprobada"
            : "JustificacionRechazada";
    events.audit(
        new AuditEntry(
            decision.tenantId(),
            decision.actor().actorId(),
            decision.current().id(),
            decision.target() == Justification.Status.APPROVED
                ? "JUSTIFICATION_APPROVED"
                : "JUSTIFICATION_REJECTED",
            decision.now(),
            Map.of("attendanceRecordId", decision.current().attendanceRecordId())));
    events.publish(
        new OutboxEvent(
            decision.tenantId(),
            context.newId(),
            "AttendanceJustification",
            decision.current().id(),
            eventType,
            decision.now(),
            decisionPayload(decision)));
  }

  private static Map<String, Object> decisionPayload(DecisionContext decision) {
    if (decision.target() == Justification.Status.APPROVED) {
      return Map.of(
          "justificationId",
          decision.current().id(),
          "attendanceRecordId",
          decision.current().attendanceRecordId(),
          "reviewerId",
          decision.actor().actorId(),
          "reviewedAt",
          decision.now().toEpochMilli());
    }
    return Map.of(
        "justificationId",
        decision.current().id(),
        "attendanceRecordId",
        decision.current().attendanceRecordId(),
        "reviewerId",
        decision.actor().actorId(),
        "rejectionReason",
        decision.rejectionReason().orElseThrow(),
        "reviewedAt",
        decision.now().toEpochMilli());
  }

  private record SubmissionContext(
      UUID tenantId, UUID recordId, Actor actor, String reason, String evidenceKey) {}

  private record DecisionContext(
      UUID tenantId,
      Actor actor,
      Justification current,
      Justification.Status target,
      Optional<String> rejectionReason,
      Instant now) {}

  private Actor requireActor(UUID tenantId, Role role) {
    Actor actor = authenticatedActor(tenantId);
    if (!actor.hasRole(role)) {
      throw new SecurityException("The authenticated user has no required role");
    }
    return actor;
  }

  private Actor requireReviewer(UUID tenantId) {
    Actor actor = authenticatedActor(tenantId);
    if (!actor.hasRole(Role.TEACHER)) {
      throw new SecurityException("Only teachers or tutors can decide justifications");
    }
    return actor;
  }

  private Actor requireAnyRole(UUID tenantId) {
    Actor actor = authenticatedActor(tenantId);
    if (!actor.hasRole(Role.REPRESENTATIVE)
        && !actor.hasRole(Role.TEACHER)
        && !actor.hasRole(Role.TUTOR)) {
      throw new SecurityException("Role is not authorized");
    }
    return actor;
  }

  private Actor authenticatedActor(UUID tenantId) {
    Actor actor = context.currentActor();
    if (!actor.tenantId().equals(tenantId)) {
      throw new SecurityException("Tenant mismatch");
    }
    repository.establecerTenant(tenantId);
    return actor;
  }

  private static void requireRepresented(Actor actor, UUID studentId) {
    if (!actor.represents(studentId)) {
      throw new SecurityException("Student is not represented by this user");
    }
  }

  private static void requireAccess(Actor actor, Justification item) {
    if (actor.hasRole(Role.REPRESENTATIVE)
        && !actor.hasRole(Role.TEACHER)
        && !item.representativeId().equals(actor.actorId())) {
      throw new SecurityException("Representatives can only access their own justifications");
    }
  }

  private static void requireUnjustifiedAbsence(RegistroAsistencia record) {
    if (record.estado() != EstadoAsistencia.FALTA_INJUSTIFICADA) {
      throw new ConflictoAsistenciaException("Only an unjustified absence can be justified");
    }
  }

  private static void validateContentType(String contentType) {
    if (!(contentType.equals("application/pdf")
        || contentType.equals("image/jpeg")
        || contentType.equals("image/png"))) {
      throw new IllegalArgumentException("Evidence must be a PDF, JPEG or PNG file");
    }
  }
}
