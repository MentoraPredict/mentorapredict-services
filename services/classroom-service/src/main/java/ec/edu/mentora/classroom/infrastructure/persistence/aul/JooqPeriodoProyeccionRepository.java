package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.PeriodoProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.PeriodoProyectado;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the academic period projection. */
@Repository
public class JooqPeriodoProyeccionRepository implements PeriodoProyeccion {

  private static final String UPSERT =
      "insert into aul.periodo_local"
          + " (tenant_id, periodo_id, anio_id, anio_lectivo, tipo, inicia_en, termina_en,"
          + "  estado, ocurrido_en)"
          + " values (?, ?, ?, ?, ?, ?, ?, ?, cast(? as timestamptz))"
          + " on conflict (tenant_id, periodo_id) do update"
          + " set anio_id = excluded.anio_id, anio_lectivo = excluded.anio_lectivo,"
          + "     tipo = coalesce(excluded.tipo, aul.periodo_local.tipo),"
          + "     inicia_en = coalesce(excluded.inicia_en, aul.periodo_local.inicia_en),"
          + "     termina_en = coalesce(excluded.termina_en, aul.periodo_local.termina_en),"
          + "     estado = excluded.estado, ocurrido_en = excluded.ocurrido_en,"
          + "     actualizado_en = now()"
          + " where excluded.ocurrido_en > aul.periodo_local.ocurrido_en";

  private final DSLContext dsl;

  public JooqPeriodoProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void guardar(PeriodoProyectado periodo) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(
                UPSERT,
                tenantId,
                periodo.periodoId(),
                periodo.anioId(),
                (short) periodo.anioLectivo(),
                periodo.tipo(),
                periodo.iniciaEn(),
                periodo.terminaEn(),
                periodo.estado().name(),
                AulSql.hora(periodo.ocurridoEn())));
  }
}
