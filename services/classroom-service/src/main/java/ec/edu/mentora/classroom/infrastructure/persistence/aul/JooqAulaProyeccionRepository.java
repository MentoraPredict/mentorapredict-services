package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.AulaProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.AulaDistribuida;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the classrooms created by a teaching distribution. */
@Repository
public class JooqAulaProyeccionRepository implements AulaProyeccion {

  private static final String UPSERT =
      "insert into aul.aula"
          + " (tenant_id, id, anio_lectivo, paralelo_id, asignatura_id, docente_id, nombre,"
          + "  codigo, estado)"
          + " values (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVA')"
          + " on conflict (tenant_id, anio_lectivo, paralelo_id, asignatura_id) do update"
          + " set docente_id = excluded.docente_id, nombre = excluded.nombre,"
          + "     estado = 'ACTIVA', actualizada_en = now()"
          + " returning id";

  private static final String POR_PARALELO =
      "select id from aul.aula where paralelo_id = ? order by id";

  private static final String CAMBIAR_ESTADO =
      "update aul.aula set estado = ?, actualizada_en = now()"
          + " where anio_lectivo = ? and estado <> ?";

  private final DSLContext dsl;

  public JooqAulaProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public UUID crear(AulaDistribuida aula) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            Objects.requireNonNull(
                transaction
                    .fetchSingle(
                        UPSERT,
                        tenantId,
                        aula.id(),
                        (short) aula.anioLectivo(),
                        aula.paraleloId(),
                        aula.asignaturaId(),
                        aula.docenteId(),
                        aula.nombre(),
                        aula.codigo())
                    .get("id", UUID.class)));
  }

  @Override
  public List<UUID> listarPorParalelo(UUID paraleloId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetch(POR_PARALELO, paraleloId)
                .map(record -> Objects.requireNonNull(record.get("id", UUID.class))));
  }

  @Override
  public void cambiarEstadoPorAnio(int anioLectivo, EstadoAula estado) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(CAMBIAR_ESTADO, estado.name(), (short) anioLectivo, estado.name()));
  }
}
