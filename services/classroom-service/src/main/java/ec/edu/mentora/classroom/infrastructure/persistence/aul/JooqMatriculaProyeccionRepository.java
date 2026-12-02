package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.evento.CambioMatricula;
import ec.edu.mentora.classroom.application.evento.EstadoMatricula;
import ec.edu.mentora.classroom.application.port.out.MatriculaProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.EstudianteConfirmado;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the enrollment projection. */
@Repository
public class JooqMatriculaProyeccionRepository implements MatriculaProyeccion {

  private static final String UPSERT =
      "insert into aul.estudiante_paralelo_local"
          + " (tenant_id, estudiante_id, paralelo_id, estado, nombre_visible, ocurrido_en)"
          + " values (?, ?, ?, ?, ?, cast(? as timestamptz))"
          + " on conflict (tenant_id, estudiante_id, paralelo_id) do update"
          + " set estado = excluded.estado,"
          + "     nombre_visible = coalesce(excluded.nombre_visible,"
          + "                               aul.estudiante_paralelo_local.nombre_visible),"
          + "     ocurrido_en = excluded.ocurrido_en, actualizado_en = now()"
          + " where excluded.ocurrido_en > aul.estudiante_paralelo_local.ocurrido_en";

  private static final String EFECTIVO =
      "select estado from aul.estudiante_paralelo_local"
          + " where estudiante_id = ? and paralelo_id = ?";

  private static final String CONFIRMADOS =
      "select estudiante_id, nombre_visible from aul.estudiante_paralelo_local"
          + " where paralelo_id = ? and estado = 'CONFIRMADA'"
          + " order by estudiante_id";

  private final DSLContext dsl;

  public JooqMatriculaProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public EstadoMatricula aplicar(CambioMatricula cambio) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          transaction.execute(
              UPSERT,
              tenantId,
              cambio.estudianteId(),
              cambio.paraleloId(),
              cambio.estado().name(),
              cambio.nombreVisible(),
              AulSql.hora(cambio.ocurridoEn()));
          String estado =
              Objects.requireNonNull(
                  transaction
                      .fetchSingle(EFECTIVO, cambio.estudianteId(), cambio.paraleloId())
                      .get("estado", String.class));
          return EstadoMatricula.valueOf(estado);
        });
  }

  @Override
  public List<EstudianteConfirmado> confirmados(UUID paraleloId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetch(CONFIRMADOS, paraleloId)
                .map(
                    record ->
                        new EstudianteConfirmado(
                            Objects.requireNonNull(record.get("estudiante_id", UUID.class)),
                            record.get("nombre_visible", String.class))));
  }
}
