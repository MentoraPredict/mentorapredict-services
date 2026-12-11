package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.ConsultaJustificaciones.CursorJustificacion;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.attendance.application.port.out.ActorProvider.Role;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.application.port.out.AuditPort.AuditEntry;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.DownloadGrant;
import ec.edu.mentora.attendance.application.port.out.EvidenceStoragePort.UploadGrant;
import ec.edu.mentora.attendance.application.port.out.JustificationEventsPort;
import ec.edu.mentora.attendance.application.port.out.OutboxEvent;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.JustificationDecision;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Service
public class JustificationService {
  private static final long MAX_BYTES = 10 * 1024 * 1024;
  private final AsistenciaRepositoryPort repository;
  private final ContextoAsistencia context;
  private final EvidenceStoragePort storage;
  private final JustificationEventsPort events;

  public JustificationService(
      AsistenciaRepositoryPort repository,
      ContextoAsistencia context,
      EvidenceStoragePort storage,
      JustificationEventsPort events) {
    this.repository = repository;
    this.context = context;
    this.storage = storage;
    this.events = events;
  }

  @Transactional
  public UploadGrant createEvidenceUploadGrant(
      @Nullable UUID tenantDeclarado, UUID recordId, String contentType, long size) {
    validateContentType(contentType);
    validateEvidenceSize(size);
    Actor actor = context.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(), () -> uploadGrant(actor, recordId, contentType, size));
  }

  private UploadGrant uploadGrant(Actor actor, UUID recordId, String contentType, long size) {
    RegistroAsistencia record = repository.obtenerRegistro(recordId);
    context.autorizacion().exigirRepresentanteDe(actor, record.estudianteId());
    requireUnjustifiedAbsence(record);
    String key = "tenants/" + actor.tenantId() + "/attendance/" + recordId + "/" + context.newId();
    UploadGrant grant = storage.createUploadGrant(key, contentType, size);
    audit(
        actor,
        null,
        "EVIDENCE_UPLOAD_URL_ISSUED",
        Map.of("attendanceRecordId", recordId, "objectKey", key));
    return grant;
  }

  @Transactional
  public Justification request(
      @Nullable UUID tenantDeclarado, UUID recordId, String reason, String evidenceKey) {
    return request(tenantDeclarado, recordId, reason, evidenceKey, null, null);
  }

  @Transactional
  @SuppressWarnings("checkstyle:ParameterNumber")
  public Justification request(
      @Nullable UUID tenantDeclarado,
      UUID recordId,
      String reason,
      @Nullable String evidenceKey,
      @Nullable String evidenceFileId,
      @Nullable String idempotencyKey) {
    validateSubmission(reason, evidenceKey, evidenceFileId);
    Actor actor = context.actor(tenantDeclarado);
    String trimmedReason = reason.trim();
    String trimmedKey = trimToNull(idempotencyKey);
    return TenantScope.enTenant(
        actor.tenantId(),
        () -> solicitar(actor, recordId, trimmedReason, evidenceKey, evidenceFileId, trimmedKey));
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private Justification solicitar(
      Actor actor,
      UUID recordId,
      String reason,
      @Nullable String evidenceKey,
      @Nullable String evidenceFileId,
      @Nullable String idempotencyKey) {
    if (idempotencyKey != null) {
      Optional<Justification> previa = repository.findJustificationByIdempotencyKey(idempotencyKey);
      if (previa.isPresent()) {
        if (!previa.get().representativeId().equals(actor.actorId())) {
          throw new SecurityException("The Idempotency-Key belongs to another actor");
        }
        return previa.get();
      }
    }
    RegistroAsistencia record = repository.obtenerRegistro(recordId);
    context.autorizacion().exigirRepresentanteDe(actor, record.estudianteId());
    requireUnjustifiedAbsence(record);
    if (evidenceFileId == null) {
      validateUploadedEvidence(actor.tenantId(), recordId, evidenceKey);
    }
    return persistRequest(
        new SubmissionContext(
            actor.tenantId(),
            recordId,
            actor,
            reason,
            evidenceKey,
            evidenceFileId,
            idempotencyKey));
  }

  private static void validateSubmission(
      String reason, @Nullable String evidenceKey, @Nullable String evidenceFileId) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("A reason is required");
    }
    boolean sinEvidencia =
        (evidenceKey == null || evidenceKey.isBlank())
            && (evidenceFileId == null || evidenceFileId.isBlank());
    if (sinEvidencia) {
      throw new IllegalArgumentException("Evidence is required");
    }
  }

  @Nullable
  private static String trimToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static void validateEvidenceSize(long size) {
    if (size <= 0 || size > MAX_BYTES) {
      throw new IllegalArgumentException("Evidence must be 1 byte to 10 MiB");
    }
  }

  private void validateUploadedEvidence(
      UUID tenantId, UUID recordId, @Nullable String evidenceKey) {
    if (evidenceKey == null || evidenceKey.isBlank()) {
      throw new IllegalArgumentException("Evidence is required");
    }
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
            null,
            submission.evidenceFileId(),
            submission.idempotencyKey());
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
                "justificacionId", saved.id(),
                "registroId", submission.recordId(),
                "solicitadaEn", now.toEpochMilli())));
  }

  @Transactional
  public Justification approve(@Nullable UUID tenantDeclarado, UUID id) {
    return decide(tenantDeclarado, id, Justification.Status.APPROVED, Optional.empty());
  }

  @Transactional
  public Justification reject(@Nullable UUID tenantDeclarado, UUID id, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("A rejection reason is required");
    }
    return decide(tenantDeclarado, id, Justification.Status.REJECTED, Optional.of(reason.trim()));
  }

  @Transactional
  public Justification get(@Nullable UUID tenantDeclarado, UUID id) {
    Actor actor = context.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> read(actor, id));
  }

  @Transactional
  public PaginaJustificaciones listar(
      @Nullable UUID tenantDeclarado, ConsultaJustificacionesComando comando) {
    Actor actor = context.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> pagina(actor, comando));
  }

  private PaginaJustificaciones pagina(Actor actor, ConsultaJustificacionesComando comando) {
    boolean institucional = context.autorizacion().tieneLecturaInstitucional(actor);
    boolean docente = !institucional && actor.hasRole(Role.TEACHER);
    boolean representante = !institucional && actor.hasRole(Role.REPRESENTATIVE);
    if (!institucional && !docente && !representante) {
      throw new SecurityException("The actor cannot list justifications");
    }
    int limite = normalizarTamano(comando.pageSize());
    ConsultaJustificaciones consulta =
        new ConsultaJustificaciones(
            comando.estado(),
            comando.estudianteId(),
            docente ? actor.actorId() : null,
            representante ? actor.actorId() : null,
            limite + 1,
            cursor(comando.pageToken()));
    List<JustificacionListada> filas = repository.listarJustificaciones(consulta);
    audit(
        actor,
        null,
        "JUSTIFICATION_LIST_READ",
        Map.of("justificaciones", filas.size(), "institucional", institucional));
    if (filas.size() > limite) {
      List<JustificacionListada> pagina = List.copyOf(filas.subList(0, limite));
      return new PaginaJustificaciones(pagina, cursor(pagina.get(limite - 1)));
    }
    return new PaginaJustificaciones(filas, "");
  }

  private static int normalizarTamano(int pageSize) {
    if (pageSize <= 0) {
      return 50;
    }
    return Math.min(pageSize, 200);
  }

  private static String cursor(JustificacionListada item) {
    return item.justificacion().requestedAt().toEpochMilli() + ":" + item.justificacion().id();
  }

  @Nullable
  private static CursorJustificacion cursor(@Nullable String token) {
    if (token == null || token.isBlank()) {
      return null;
    }
    String[] partes = token.split(":", 2);
    if (partes.length != 2) {
      throw new IllegalArgumentException("The page token is invalid");
    }
    try {
      return new CursorJustificacion(
          Instant.ofEpochMilli(Long.parseLong(partes[0])), UUID.fromString(partes[1]));
    } catch (RuntimeException exception) {
      throw new IllegalArgumentException("The page token is invalid", exception);
    }
  }

  private Justification read(Actor actor, UUID id) {
    Justification item = repository.findJustificationById(id);
    RegistroAsistencia record = repository.obtenerRegistro(item.attendanceRecordId());
    SesionAsistencia sesion = repository.obtenerSesion(record.sesionId());
    context
        .autorizacion()
        .exigirLecturaDeJustificacion(actor, sesion.aulaId(), record.estudianteId());
    audit(actor, id, "JUSTIFICATION_READ", Map.of("attendanceRecordId", record.id()));
    return item;
  }

  @Transactional
  public DownloadGrant createEvidenceDownloadGrant(@Nullable UUID tenantDeclarado, UUID id) {
    Actor actor = context.actor(tenantDeclarado);
    return TenantScope.enTenant(actor.tenantId(), () -> download(actor, id));
  }

  private DownloadGrant download(Actor actor, UUID id) {
    Justification item = repository.findJustificationById(id);
    RegistroAsistencia record = repository.obtenerRegistro(item.attendanceRecordId());
    SesionAsistencia sesion = repository.obtenerSesion(record.sesionId());
    context
        .autorizacion()
        .exigirLecturaDeJustificacion(actor, sesion.aulaId(), record.estudianteId());
    DownloadGrant grant = storage.createDownloadGrant(requireObjectKey(item));
    audit(actor, id, "EVIDENCE_DOWNLOAD_URL_ISSUED", Map.of("attendanceRecordId", record.id()));
    return grant;
  }

  private Justification decide(
      @Nullable UUID tenantDeclarado,
      UUID id,
      Justification.Status target,
      Optional<String> rejectionReason) {
    Actor actor = context.actor(tenantDeclarado);
    return TenantScope.enTenant(
        actor.tenantId(), () -> applyDecision(actor, id, target, rejectionReason));
  }

  private Justification applyDecision(
      Actor actor, UUID id, Justification.Status target, Optional<String> rejectionReason) {
    Justification current = repository.findJustificationById(id);
    RegistroAsistencia record = repository.obtenerRegistro(current.attendanceRecordId());
    SesionAsistencia sesion = repository.obtenerSesion(record.sesionId());
    context.autorizacion().exigirDecision(actor, sesion.aulaId());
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
    publishDecision(
        new DecisionContext(actor.tenantId(), actor, current, target, rejectionReason, now));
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
    // The raw reason of a rejection stays in the protected workflow; only the identifiers and the
    // decision instant reach the topic.
    return Map.of(
        "justificacionId",
        decision.current().id(),
        "registroId",
        decision.current().attendanceRecordId(),
        "decididaEn",
        decision.now().toEpochMilli(),
        "decisorId",
        decision.actor().actorId());
  }

  private record SubmissionContext(
      UUID tenantId,
      UUID recordId,
      Actor actor,
      String reason,
      @Nullable String evidenceKey,
      @Nullable String evidenceFileId,
      @Nullable String idempotencyKey) {}

  private record DecisionContext(
      UUID tenantId,
      Actor actor,
      Justification current,
      Justification.Status target,
      Optional<String> rejectionReason,
      Instant now) {}

  private static void requireUnjustifiedAbsence(RegistroAsistencia record) {
    if (record.estado() != EstadoAsistencia.FALTA_INJUSTIFICADA) {
      throw new ConflictoAsistenciaException("Only an unjustified absence can be justified");
    }
  }

  private static String requireObjectKey(Justification item) {
    if (item.evidenceObjectKey() == null || item.evidenceObjectKey().isBlank()) {
      throw new IllegalArgumentException(
          "File-service evidence is downloaded through the Module A file service");
    }
    return item.evidenceObjectKey();
  }

  private static void validateContentType(String contentType) {
    if (!(contentType.equals("application/pdf")
        || contentType.equals("image/jpeg")
        || contentType.equals("image/png"))) {
      throw new IllegalArgumentException("Evidence must be a PDF, JPEG or PNG file");
    }
  }

  private void audit(
      Actor actor, @Nullable UUID justificationId, String action, Map<String, Object> details) {
    events.audit(
        new AuditEntry(
            actor.tenantId(), actor.actorId(), justificationId, action, context.now(), details));
  }
}
