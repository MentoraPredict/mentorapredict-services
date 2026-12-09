package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.Justification;
import ec.edu.mentora.attendance.domain.JustificationDecision;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@Repository
public class AsistenciaJooqRepository implements AsistenciaRepositoryPort {

  private final DSLContext sql;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public AsistenciaJooqRepository(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public SesionAsistencia abrirSesion(SesionAsistencia sesion) {
    UUID tenantId = tenant();
    requireTenant(sesion.tenantId(), tenantId);
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    Record row =
        tx.fetchOne(
            """
            insert into sesion_asistencia
              (tenant_id, id, aula_id, fecha, estado, abierta_en)
            values (?, ?, ?, ?, 'ABIERTA', cast(? as timestamptz))
            on conflict do nothing
            returning id, tenant_id, aula_id, fecha, estado, abierta_en, cerrada_en
            """,
            sesion.tenantId(),
            sesion.id(),
            sesion.aulaId(),
            sesion.fecha(),
            sesion.abiertaEn());
    if (row == null) {
      throw new ConflictoAsistenciaException(
          "An attendance session already exists for this classroom and date");
    }
    return mapSession(row);
  }

  @Override
  public SesionAsistencia obtenerSesion(UUID sesionId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select id, tenant_id, aula_id, fecha, estado, abierta_en, cerrada_en
                from sesion_asistencia where tenant_id = ? and id = ?
                """,
                tenantId,
                sesionId);
    if (row == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    return mapSession(row);
  }

  @Override
  public void bloquearSesionAbierta(UUID sesionId) {
    UUID tenantId = tenant();
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    // Shared row locks allow concurrent roll calls but block a session-closing UPDATE.
    Record locked =
        tx.fetchOne(
            """
            select id from sesion_asistencia
            where tenant_id = ? and id = ? and estado = 'ABIERTA'
            for share
            """,
            tenantId,
            sesionId);
    if (locked != null) {
      return;
    }
    Record current =
        tx.fetchOne(
            "select estado from sesion_asistencia where tenant_id = ? and id = ?",
            tenantId,
            sesionId);
    if (current == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    throw new ConflictoAsistenciaException("Attendance session is already closed");
  }

  @Override
  public RegistroAsistencia registrar(RegistroAsistencia registro) {
    UUID tenantId = tenant();
    requireTenant(registro.tenantId(), tenantId);
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    try {
      Record row =
          tx.fetchOne(
              """
              insert into registro_asistencia
                (tenant_id, id, sesion_id, estudiante_id, estado, registrada_en)
              values (?, ?, ?, ?, ?, cast(? as timestamptz))
              on conflict do nothing
              returning id, tenant_id, sesion_id, estudiante_id, estado, registrada_en
              """,
              registro.tenantId(),
              registro.id(),
              registro.sesionId(),
              registro.estudianteId(),
              registro.estado().name(),
              registro.registradaEn());
      if (row == null) {
        throw new ConflictoAsistenciaException(
            "This student already has an attendance record in the session");
      }
      return mapAttendance(row);
    } catch (DataAccessException exception) {
      if (isUniqueViolation(exception)) {
        throw new ConflictoAsistenciaException(
            "This student already has an attendance record in the session");
      }
      throw exception;
    }
  }

  @Override
  public RegistroAsistencia obtenerRegistro(UUID registroId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select id, tenant_id, sesion_id, estudiante_id, estado, registrada_en
                from registro_asistencia where tenant_id = ? and id = ?
                """,
                tenantId,
                registroId);
    if (row == null) {
      throw new RecursoNoEncontradoException("Attendance record not found");
    }
    return mapAttendance(row);
  }

  @Override
  public boolean markAsJustified(UUID registroId) {
    UUID tenantId = tenant();
    Record updated =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                update registro_asistencia set estado = 'FALTA_JUSTIFICADA'
                where tenant_id = ? and id = ? and estado = 'FALTA_INJUSTIFICADA'
                returning id
                """,
                tenantId,
                registroId);
    return updated != null;
  }

  @Override
  public Justification createJustification(Justification item) {
    UUID tenantId = tenant();
    requireTenant(item.tenantId(), tenantId);
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    try {
      Record row =
          tx.fetchOne(
              """
              insert into attendance_justification
                (tenant_id, id, attendance_record_id, representative_id, reason,
                 evidence_object_key, status, requested_at)
              values (?, ?, ?, ?, ?, ?, 'REQUESTED', cast(? as timestamptz))
              returning tenant_id, id, attendance_record_id, representative_id, reason,
                evidence_object_key, status, requested_at, reviewer_id, reviewed_at, rejection_reason
              """,
              item.tenantId(),
              item.id(),
              item.attendanceRecordId(),
              item.representativeId(),
              item.reason(),
              item.evidenceObjectKey(),
              item.requestedAt());
      if (row == null) {
        throw new IllegalStateException("The justification insert returned no row");
      }
      return mapJustification(row);
    } catch (DataAccessException exception) {
      if (isUniqueViolation(exception)) {
        throw new ConflictoAsistenciaException(
            "An attendance record already has a justification request");
      }
      throw exception;
    }
  }

  @Override
  public Justification findJustificationById(UUID justificationId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select tenant_id, id, attendance_record_id, representative_id, reason,
                  evidence_object_key, status, requested_at, reviewer_id, reviewed_at,
                  rejection_reason
                from attendance_justification where tenant_id = ? and id = ?
                """,
                tenantId,
                justificationId);
    if (row == null) {
      throw new RecursoNoEncontradoException("Attendance justification not found");
    }
    return mapJustification(row);
  }

  @Override
  public boolean decideJustificationIfRequested(UUID id, JustificationDecision decision) {
    UUID tenantId = tenant();
    return TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                update attendance_justification
                set status = ?, reviewer_id = ?, reviewed_at = cast(? as timestamptz),
                  rejection_reason = nullif(?, '')
                where tenant_id = ? and id = ? and status = 'REQUESTED'
                returning id
                """,
                decision.status().name(),
                decision.reviewerId(),
                decision.reviewedAt(),
                decision.rejectionReason().orElse(""),
                tenantId,
                id)
        != null;
  }

  @Override
  public boolean cerrarSesion(UUID sesionId, Instant instanteServidor) {
    UUID tenantId = tenant();
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    Record updated =
        tx.fetchOne(
            """
            update sesion_asistencia
            set estado = 'CERRADA', cerrada_en = cast(? as timestamptz)
            where tenant_id = ? and id = ? and estado = 'ABIERTA'
            returning id
            """,
            instanteServidor,
            tenantId,
            sesionId);
    if (updated != null) {
      return true;
    }
    Record current =
        tx.fetchOne(
            "select estado from sesion_asistencia where tenant_id = ? and id = ?",
            tenantId,
            sesionId);
    if (current == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    return false;
  }

  @Override
  public List<RegistroAsistencia> listarPorSesion(UUID sesionId) {
    UUID tenantId = tenant();
    return TenantSql.enTenant(sql, tenantId)
        .fetch(
            """
            select id, tenant_id, sesion_id, estudiante_id, estado, registrada_en
            from registro_asistencia
            where tenant_id = ? and sesion_id = ?
            order by registrada_en, estudiante_id
            """,
            tenantId,
            sesionId)
        .map(AsistenciaJooqRepository::mapAttendance);
  }

  private static UUID tenant() {
    return TenantContext.require();
  }

  private static void requireTenant(UUID entityTenantId, UUID tenantId) {
    if (!entityTenantId.equals(tenantId)) {
      throw new IllegalArgumentException("The entity belongs to another institution");
    }
  }

  private static SesionAsistencia mapSession(Record row) {
    String estado = row.get("estado", String.class);
    return new SesionAsistencia(
        row.get("id", UUID.class),
        row.get("tenant_id", UUID.class),
        row.get("aula_id", UUID.class),
        row.get("fecha", LocalDate.class),
        SesionAsistencia.EstadoSesion.valueOf(estado),
        row.get("abierta_en", Instant.class),
        row.get("cerrada_en", Instant.class));
  }

  private static RegistroAsistencia mapAttendance(Record row) {
    return new RegistroAsistencia(
        row.get("id", UUID.class),
        row.get("tenant_id", UUID.class),
        row.get("sesion_id", UUID.class),
        row.get("estudiante_id", UUID.class),
        EstadoAsistencia.valueOf(row.get("estado", String.class)),
        row.get("registrada_en", Instant.class));
  }

  private static Justification mapJustification(Record row) {
    @Nullable UUID reviewer = row.get("reviewer_id", UUID.class);
    @Nullable Instant reviewed = row.get("reviewed_at", Instant.class);
    @Nullable String rejection = row.get("rejection_reason", String.class);
    return new Justification(
        row.get("id", UUID.class),
        row.get("tenant_id", UUID.class),
        row.get("attendance_record_id", UUID.class),
        row.get("representative_id", UUID.class),
        row.get("reason", String.class),
        row.get("evidence_object_key", String.class),
        Justification.Status.valueOf(row.get("status", String.class)),
        row.get("requested_at", Instant.class),
        reviewer,
        reviewed,
        rejection);
  }

  private static boolean isUniqueViolation(Throwable exception) {
    Throwable cause = exception;
    while (cause != null) {
      if (cause instanceof SQLException sqlException
          && "23505".equals(sqlException.getSQLState())) {
        return true;
      }
      cause = cause.getCause();
    }
    return false;
  }
}
