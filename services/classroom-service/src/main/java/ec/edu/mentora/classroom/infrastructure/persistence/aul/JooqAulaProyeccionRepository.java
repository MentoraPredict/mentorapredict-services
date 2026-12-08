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

/**
 * jOOQ adapter of the classrooms created by a teaching distribution.
 *
 * <p>The insert and the update are separated so the adapter can report whether the classroom is
 * new: only a new classroom produces {@code AulaCreada}.
 */
@Repository
public class JooqAulaProyeccionRepository implements AulaProyeccion {

  private static final String INSERTAR =
      "insert into aul.aula"
          + " (tenant_id, id, anio_lectivo, paralelo_id, asignatura_id, docente_id, nombre,"
          + "  codigo, estado)"
          + " values (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVA')"
          + " on conflict (tenant_id, anio_lectivo, paralelo_id, asignatura_id) do nothing"
          + " returning id";

  private static final String ACTUALIZAR =
      "update aul.aula set docente_id = ?, nombre = ?, estado = 'ACTIVA', actualizada_en = now()"
          + " where tenant_id = ? and anio_lectivo = ? and paralelo_id = ? and asignatura_id = ?"
          + " returning id";

  private static final String POR_PARALELO =
      "select id from aul.aula where paralelo_id = ? order by id";

  private static final String CAMBIAR_ESTADO =
      "update aul.aula set estado = ?, actualizada_en = now()"
          + " where anio_lectivo = ? and estado <> ?"
          + " returning id";

  private final DSLContext dsl;

  public JooqAulaProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Resultado crear(AulaDistribuida aula) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          UUID insertada =
              transaction
                  .fetchOptional(
                      INSERTAR,
                      tenantId,
                      aula.id(),
                      (short) aula.anioLectivo(),
                      aula.paraleloId(),
                      aula.asignaturaId(),
                      aula.docenteId(),
                      aula.nombre(),
                      aula.codigo())
                  .map(record -> Objects.requireNonNull(record.get("id", UUID.class)))
                  .orElse(null);
          if (insertada != null) {
            return new Resultado(insertada, true);
          }
          UUID existente =
              Objects.requireNonNull(
                  transaction
                      .fetchSingle(
                          ACTUALIZAR,
                          aula.docenteId(),
                          aula.nombre(),
                          tenantId,
                          (short) aula.anioLectivo(),
                          aula.paraleloId(),
                          aula.asignaturaId())
                      .get("id", UUID.class));
          return new Resultado(existente, false);
        });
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
  public List<UUID> cambiarEstadoPorAnio(int anioLectivo, EstadoAula estado) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction
                .fetch(CAMBIAR_ESTADO, estado.name(), (short) anioLectivo, estado.name())
                .map(record -> Objects.requireNonNull(record.get("id", UUID.class))));
  }
}
