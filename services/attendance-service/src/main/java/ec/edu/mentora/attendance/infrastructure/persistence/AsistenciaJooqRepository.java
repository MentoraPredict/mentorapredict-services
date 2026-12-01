package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.ConflictoAsistenciaException;
import ec.edu.mentora.attendance.application.RecursoNoEncontradoException;
import ec.edu.mentora.attendance.application.port.out.AsistenciaRepositoryPort;
import ec.edu.mentora.attendance.domain.EstadoAsistencia;
import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

@Repository
public class AsistenciaJooqRepository implements AsistenciaRepositoryPort {

  private final DSLContext sql;

  public AsistenciaJooqRepository(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public void establecerTenant(UUID tenantId) {
    sql.fetchValue(
        "select set_config('app.tenant_id', ?, true)", String.class, tenantId.toString());
  }

  @Override
  public SesionAsistencia abrirSesion(SesionAsistencia sesion) {
    Record row =
        sql.fetchOne(
            """
            insert into sesion_asistencia
              (tenant_id, id, aula_id, fecha, estado, abierta_en)
            values (?, ?, ?, ?, 'ABIERTA', ?)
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
    Record row =
        sql.fetchOne(
            """
            select id, tenant_id, aula_id, fecha, estado, abierta_en, cerrada_en
            from sesion_asistencia where id = ?
            """,
            sesionId);
    if (row == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    return mapSession(row);
  }

  @Override
  public void bloquearSesionAbierta(UUID sesionId) {
    // Shared row locks allow concurrent roll calls but block a session-closing UPDATE.
    Record locked =
        sql.fetchOne(
            """
            select id from sesion_asistencia
            where id = ? and estado = 'ABIERTA'
            for share
            """,
            sesionId);
    if (locked != null) {
      return;
    }
    Record current = sql.fetchOne("select estado from sesion_asistencia where id = ?", sesionId);
    if (current == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    throw new ConflictoAsistenciaException("Attendance session is already closed");
  }

  @Override
  public RegistroAsistencia registrar(RegistroAsistencia registro) {
    try {
      Record row =
          sql.fetchOne(
              """
              insert into registro_asistencia
                (tenant_id, id, sesion_id, estudiante_id, estado, registrada_en)
              values (?, ?, ?, ?, ?, ?)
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
  public boolean cerrarSesion(UUID sesionId, Instant instanteServidor) {
    Record updated =
        sql.fetchOne(
            """
            update sesion_asistencia
            set estado = 'CERRADA', cerrada_en = ?
            where id = ? and estado = 'ABIERTA'
            returning id
            """,
            instanteServidor,
            sesionId);
    if (updated != null) {
      return true;
    }
    Record current = sql.fetchOne("select estado from sesion_asistencia where id = ?", sesionId);
    if (current == null) {
      throw new RecursoNoEncontradoException("Attendance session not found");
    }
    return false;
  }

  @Override
  public List<RegistroAsistencia> listarPorSesion(UUID sesionId) {
    return sql.fetch(
            """
            select id, tenant_id, sesion_id, estudiante_id, estado, registrada_en
            from registro_asistencia
            where sesion_id = ?
            order by registrada_en, estudiante_id
            """,
            sesionId)
        .map(AsistenciaJooqRepository::mapAttendance);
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
