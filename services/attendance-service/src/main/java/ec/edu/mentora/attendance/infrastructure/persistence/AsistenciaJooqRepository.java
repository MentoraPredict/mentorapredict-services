package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.ConflictoVersionException;
import ec.edu.mentora.attendance.application.ConsultaJustificaciones;
import ec.edu.mentora.attendance.application.JustificacionListada;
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
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

@SuppressWarnings("checkstyle:ClassFanOutComplexity")
@SuppressFBWarnings(
    value = "VA_FORMAT_STRING_USES_NEWLINE",
    justification =
        "The format strings are SQL text blocks; their newlines are spacing, not output.")
@Repository
public class AsistenciaJooqRepository implements AsistenciaRepositoryPort {

  private static final String SESSION_COLUMNS =
      "id, tenant_id, aula_id, fecha, estado, abierta_en, cerrada_en";
  private static final String ATTENDANCE_COLUMNS =
      "id, tenant_id, sesion_id, estudiante_id, estado, registrada_en, version,"
          + " dispositivo_registrado_en, dispositivo_offset_minutos";
  private static final String JUSTIFICATION_COLUMNS =
      "j.tenant_id, j.id, j.attendance_record_id, j.representative_id, j.reason,"
          + " j.evidence_object_key, j.status, j.requested_at, j.reviewer_id, j.reviewed_at,"
          + " j.rejection_reason, j.evidence_file_id, j.idempotency_key";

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
            on conflict (tenant_id, aula_id, fecha) do nothing
            returning %s
            """
                .formatted(SESSION_COLUMNS),
            sesion.tenantId(),
            sesion.id(),
            sesion.aulaId(),
            sesion.fecha(),
            sesion.abiertaEn());
    if (row != null) {
      return mapSession(row);
    }
    return buscarSesionPorAulaYFecha(sesion.aulaId(), sesion.fecha())
        .orElseThrow(
            () ->
                new ConflictoAsistenciaException(
                    "The attendance session could not be opened or found"));
  }

  @Override
  public Optional<SesionAsistencia> buscarSesionPorAulaYFecha(UUID aulaId, LocalDate fecha) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select %s from sesion_asistencia
                where tenant_id = ? and aula_id = ? and fecha = ?
                """
                    .formatted(SESSION_COLUMNS),
                tenantId,
                aulaId,
                fecha);
    return Optional.ofNullable(row).map(AsistenciaJooqRepository::mapSession);
  }

  @Override
  public SesionAsistencia obtenerSesion(UUID sesionId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select %s from sesion_asistencia where tenant_id = ? and id = ?
                """
                    .formatted(SESSION_COLUMNS),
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
    return insertarSiEsNuevo(registro, registro.id());
  }

  @Override
  public RegistroAsistencia registrarSincronizado(RegistroAsistencia registro) {
    return insertarSiEsNuevo(registro, registro.id());
  }

  private RegistroAsistencia insertarSiEsNuevo(RegistroAsistencia registro, UUID recordId) {
    UUID tenantId = tenant();
    requireTenant(registro.tenantId(), tenantId);
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    try {
      Record row =
          tx.fetchOne(
              """
              insert into registro_asistencia
                (tenant_id, id, sesion_id, estudiante_id, estado, registrada_en, version,
                 dispositivo_registrado_en, dispositivo_offset_minutos)
              values (?, ?, ?, ?, ?, cast(? as timestamptz), 0,
                      cast(? as timestamptz), ?)
              on conflict do nothing
              returning %s
              """
                  .formatted(ATTENDANCE_COLUMNS),
              registro.tenantId(),
              recordId,
              registro.sesionId(),
              registro.estudianteId(),
              registro.estado().name(),
              registro.registradaEn(),
              registro.dispositivoRegistradoEn(),
              registro.dispositivoOffsetMinutos());
      if (row != null) {
        return mapAttendance(row);
      }
    } catch (DataAccessException exception) {
      if (!isUniqueViolation(exception)) {
        throw exception;
      }
    }
    return resolverConflictoDeRegistro(registro, recordId);
  }

  private RegistroAsistencia resolverConflictoDeRegistro(
      RegistroAsistencia registro, UUID recordId) {
    Optional<RegistroAsistencia> porId = buscarRegistroPorId(recordId);
    if (porId.isPresent()) {
      return sameStateOrConflict(porId.get(), registro);
    }
    Optional<RegistroAsistencia> porEstudiante =
        buscarRegistroDeEstudiante(registro.sesionId(), registro.estudianteId());
    if (porEstudiante.isPresent()) {
      return sameStateOrConflict(porEstudiante.get(), registro);
    }
    throw new ConflictoAsistenciaException(
        "This student already has an attendance record in the session");
  }

  private static RegistroAsistencia sameStateOrConflict(
      RegistroAsistencia stored, RegistroAsistencia requested) {
    if (stored.estado() == requested.estado()) {
      return stored;
    }
    throw new ConflictoAsistenciaException(
        "The student already has a different attendance state in this session");
  }

  @Override
  public Optional<RegistroAsistencia> buscarRegistroPorId(UUID registroId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                "select %s from registro_asistencia where tenant_id = ? and id = ?"
                    .formatted(ATTENDANCE_COLUMNS),
                tenantId,
                registroId);
    return Optional.ofNullable(row).map(AsistenciaJooqRepository::mapAttendance);
  }

  @Override
  public Optional<RegistroAsistencia> buscarRegistroDeEstudiante(UUID sesionId, UUID estudianteId) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select %s from registro_asistencia
                where tenant_id = ? and sesion_id = ? and estudiante_id = ?
                """
                    .formatted(ATTENDANCE_COLUMNS),
                tenantId,
                sesionId,
                estudianteId);
    return Optional.ofNullable(row).map(AsistenciaJooqRepository::mapAttendance);
  }

  @Override
  public RegistroAsistencia obtenerRegistro(UUID registroId) {
    return buscarRegistroPorId(registroId)
        .orElseThrow(() -> new RecursoNoEncontradoException("Attendance record not found"));
  }

  @Override
  public RegistroAsistencia corregir(CorreccionAsistencia correccion) {
    UUID tenantId = tenant();
    DSLContext tx = TenantSql.enTenant(sql, tenantId);
    Record updated =
        tx.fetchOne(
            """
            update registro_asistencia
            set estado = ?, version = version + 1,
                dispositivo_registrado_en = coalesce(
                    cast(? as timestamptz), dispositivo_registrado_en),
                dispositivo_offset_minutos = coalesce(?, dispositivo_offset_minutos)
            where tenant_id = ? and id = ? and version = ?
            returning %s
            """
                .formatted(ATTENDANCE_COLUMNS),
            correccion.nuevoEstado().name(),
            correccion.dispositivoRegistradoEn(),
            correccion.dispositivoOffsetMinutos(),
            tenantId,
            correccion.registroId(),
            correccion.versionEsperada());
    if (updated != null) {
      return mapAttendance(updated);
    }
    Record current =
        tx.fetchOne(
            "select id from registro_asistencia where tenant_id = ? and id = ?",
            tenantId,
            correccion.registroId());
    if (current == null) {
      throw new RecursoNoEncontradoException("Attendance record not found");
    }
    throw new ConflictoVersionException("The attendance record was changed by another request");
  }

  @Override
  public boolean markAsJustified(UUID registroId) {
    UUID tenantId = tenant();
    Record updated =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                update registro_asistencia set estado = 'FALTA_JUSTIFICADA', version = version + 1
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
                 evidence_object_key, evidence_file_id, idempotency_key, status, requested_at)
              values (?, ?, ?, ?, ?, ?, ?, ?, 'REQUESTED', cast(? as timestamptz))
              returning tenant_id, id, attendance_record_id, representative_id, reason,
                evidence_object_key, status, requested_at, reviewer_id, reviewed_at,
                rejection_reason, evidence_file_id, idempotency_key
              """,
              item.tenantId(),
              item.id(),
              item.attendanceRecordId(),
              item.representativeId(),
              item.reason(),
              item.evidenceObjectKey(),
              item.evidenceFileId(),
              item.idempotencyKey(),
              item.requestedAt());
      if (row == null) {
        throw new IllegalStateException("The justification insert returned no row");
      }
      return mapJustification(row);
    } catch (DataAccessException exception) {
      if (isUniqueViolation(exception)) {
        return repetida(item);
      }
      throw exception;
    }
  }

  private Justification repetida(Justification item) {
    if (item.idempotencyKey() != null && !item.idempotencyKey().isBlank()) {
      Optional<Justification> previa = findJustificationByIdempotencyKey(item.idempotencyKey());
      if (previa.isPresent()) {
        return previa.get();
      }
    }
    throw new ConflictoAsistenciaException(
        "An attendance record already has a justification request");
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
                  rejection_reason, evidence_file_id, idempotency_key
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
  public Optional<Justification> findJustificationByIdempotencyKey(String clave) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select tenant_id, id, attendance_record_id, representative_id, reason,
                  evidence_object_key, status, requested_at, reviewer_id, reviewed_at,
                  rejection_reason, evidence_file_id, idempotency_key
                from attendance_justification
                where tenant_id = ? and idempotency_key = ?
                """,
                tenantId,
                clave);
    return row == null ? Optional.empty() : Optional.of(mapJustification(row));
  }

  @Override
  public List<JustificacionListada> listarJustificaciones(ConsultaJustificaciones consulta) {
    UUID tenantId = tenant();
    StringBuilder query =
        new StringBuilder("select ")
            .append(JUSTIFICATION_COLUMNS)
            .append(", r.estudiante_id, s.aula_id")
            .append(" from attendance_justification j")
            .append(" join registro_asistencia r")
            .append(" on r.tenant_id = j.tenant_id and r.id = j.attendance_record_id")
            .append(" join sesion_asistencia s")
            .append(" on s.tenant_id = r.tenant_id and s.id = r.sesion_id")
            .append(" where j.tenant_id = ?");
    java.util.List<Object> args = new java.util.ArrayList<>();
    args.add(tenantId);
    if (consulta.estado() != null) {
      query.append(" and j.status = ?");
      args.add(consulta.estado().name());
    }
    if (consulta.estudianteId() != null) {
      query.append(" and r.estudiante_id = ?");
      args.add(consulta.estudianteId());
    }
    appendRelacion(query, args, consulta);
    if (consulta.cursor() != null) {
      query.append(" and (j.requested_at, j.id) > (cast(? as timestamptz), ?)");
      args.add(consulta.cursor().solicitadaEn());
      args.add(consulta.cursor().id());
    }
    query.append(" order by j.requested_at, j.id limit ?");
    args.add(consulta.limite());
    return TenantSql.enTenant(sql, tenantId)
        .fetch(query.toString(), args.toArray())
        .map(
            row ->
                new JustificacionListada(
                    mapJustification(row),
                    row.get("estudiante_id", UUID.class),
                    row.get("aula_id", UUID.class)));
  }

  private static void appendRelacion(
      StringBuilder query, java.util.List<Object> args, ConsultaJustificaciones consulta) {
    if (consulta.docenteId() != null) {
      query.append(
          " and exists (select 1 from aula_docente d where d.tenant_id = j.tenant_id"
              + " and d.aula_id = s.aula_id and d.docente_id = ? and d.vigente)");
      args.add(consulta.docenteId());
    }
    if (consulta.representanteId() != null) {
      query.append(
          " and exists (select 1 from representante_estudiante v where v.tenant_id = j.tenant_id"
              + " and v.estudiante_id = r.estudiante_id and v.representante_id = ? and v.vigente)");
      args.add(consulta.representanteId());
    }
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
    return listarPorSesion(sesionId, null, Integer.MAX_VALUE, null);
  }

  @Override
  public List<RegistroAsistencia> listarPorSesion(
      UUID sesionId,
      @Nullable EstadoAsistencia estado,
      int limite,
      @Nullable CursorAsistencia cursor) {
    UUID tenantId = tenant();
    StringBuilder query =
        new StringBuilder("select ")
            .append(ATTENDANCE_COLUMNS)
            .append(" from registro_asistencia")
            .append(" where tenant_id = ? and sesion_id = ?");
    if (estado != null) {
      query.append(" and estado = ?");
    }
    if (cursor != null) {
      query.append(" and (registrada_en, id) > (cast(? as timestamptz), ?)");
    }
    query.append(" order by registrada_en, id limit ?");
    Object[] args = buildSessionArgs(tenantId, sesionId, estado, cursor, limite);
    return TenantSql.enTenant(sql, tenantId)
        .fetch(query.toString(), args)
        .map(AsistenciaJooqRepository::mapAttendance);
  }

  @SuppressWarnings("checkstyle:ParameterNumber")
  private static Object[] buildSessionArgs(
      UUID tenantId,
      UUID sesionId,
      @Nullable EstadoAsistencia estado,
      @Nullable CursorAsistencia cursor,
      int limite) {
    java.util.List<Object> args = new java.util.ArrayList<>();
    args.add(tenantId);
    args.add(sesionId);
    if (estado != null) {
      args.add(estado.name());
    }
    if (cursor != null) {
      args.add(cursor.registradaEn());
      args.add(cursor.id());
    }
    args.add(limite);
    return args.toArray();
  }

  @Override
  public List<RegistroAsistencia> listarPorEstudiante(ConsultaAsistencia consulta) {
    return listarEnRangoDeFechas(
        """
        select r.id, r.tenant_id, r.sesion_id, r.estudiante_id, r.estado, r.registrada_en,
          r.version, r.dispositivo_registrado_en, r.dispositivo_offset_minutos
        from registro_asistencia r
        join sesion_asistencia s on s.tenant_id = r.tenant_id and s.id = r.sesion_id
        where r.tenant_id = ? and r.estudiante_id = ?
          and s.fecha between ? and ?
        %s
        order by r.registrada_en, r.id limit ?
        """
            .formatted(cursorPredicateForJoin(consulta.cursor())),
        consulta);
  }

  @Override
  public List<RegistroAsistencia> listarPorAula(ConsultaAsistencia consulta) {
    return listarEnRangoDeFechas(
        """
        select r.id, r.tenant_id, r.sesion_id, r.estudiante_id, r.estado, r.registrada_en,
          r.version, r.dispositivo_registrado_en, r.dispositivo_offset_minutos
        from registro_asistencia r
        join sesion_asistencia s on s.tenant_id = r.tenant_id and s.id = r.sesion_id
        where r.tenant_id = ? and s.aula_id = ?
          and s.fecha between ? and ?
        %s
        order by r.registrada_en, r.id limit ?
        """
            .formatted(cursorPredicateForJoin(consulta.cursor())),
        consulta);
  }

  private List<RegistroAsistencia> listarEnRangoDeFechas(
      String query, ConsultaAsistencia consulta) {
    UUID tenantId = tenant();
    java.util.List<Object> args = new java.util.ArrayList<>();
    args.add(tenantId);
    args.add(consulta.entidadId());
    args.add(consulta.desde());
    args.add(consulta.hasta());
    if (consulta.cursor() != null) {
      args.add(consulta.cursor().registradaEn());
      args.add(consulta.cursor().id());
    }
    args.add(consulta.limite());
    return TenantSql.enTenant(sql, tenantId)
        .fetch(query, args.toArray())
        .map(AsistenciaJooqRepository::mapAttendance);
  }

  private static String cursorPredicateForJoin(@Nullable CursorAsistencia cursor) {
    return cursor == null ? "" : "and (r.registrada_en, r.id) > (cast(? as timestamptz), ?)";
  }

  @Override
  public boolean registrarIdempotencia(
      String clave, String operacion, UUID sesionId, @Nullable UUID registroId) {
    UUID tenantId = tenant();
    int inserted =
        TenantSql.enTenant(sql, tenantId)
            .execute(
                """
                insert into attendance_idempotency
                  (tenant_id, clave, operacion, sesion_id, registro_id)
                values (?, ?, ?, ?, ?)
                on conflict (tenant_id, clave, operacion) do nothing
                """,
                tenantId,
                clave,
                operacion,
                sesionId,
                registroId);
    return inserted == 1;
  }

  @Override
  public Optional<UUID> buscarIdempotencia(String clave, String operacion) {
    UUID tenantId = tenant();
    Record row =
        TenantSql.enTenant(sql, tenantId)
            .fetchOne(
                """
                select registro_id from attendance_idempotency
                where tenant_id = ? and clave = ? and operacion = ?
                """,
                tenantId,
                clave,
                operacion);
    return row == null ? Optional.empty() : Optional.ofNullable(row.get("registro_id", UUID.class));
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
        row.get("registrada_en", Instant.class),
        row.get("version", Long.class),
        row.get("dispositivo_registrado_en", Instant.class),
        row.get("dispositivo_offset_minutos", Integer.class));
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
        rejection,
        row.get("evidence_file_id", String.class),
        row.get("idempotency_key", String.class));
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
