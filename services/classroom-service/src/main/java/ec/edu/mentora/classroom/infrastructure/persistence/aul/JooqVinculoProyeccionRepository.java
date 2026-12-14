package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.evento.VinculoActualizado;
import ec.edu.mentora.classroom.application.port.out.VinculoProyeccion;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the representative link projection. */
@Repository
public class JooqVinculoProyeccionRepository implements VinculoProyeccion {

  private static final String UPSERT =
      "insert into aul.representante_estudiante"
          + " (tenant_id, vinculo_id, representante_id, estudiante_id, tipo_relacion, vigente,"
          + "  ocurrido_en)"
          + " values (?, ?, ?, ?, ?, ?, cast(? as timestamptz))"
          + " on conflict (tenant_id, vinculo_id) do update"
          + " set representante_id = excluded.representante_id,"
          + "     estudiante_id = excluded.estudiante_id,"
          + "     tipo_relacion = coalesce(excluded.tipo_relacion,"
          + "                            aul.representante_estudiante.tipo_relacion),"
          + "     vigente = excluded.vigente,"
          + "     ocurrido_en = excluded.ocurrido_en, actualizado_en = now()"
          + " where excluded.ocurrido_en > aul.representante_estudiante.ocurrido_en";

  private final DSLContext dsl;

  public JooqVinculoProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void guardar(VinculoActualizado vinculo) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(
                UPSERT,
                tenantId,
                vinculo.vinculoId(),
                vinculo.representanteId(),
                vinculo.estudianteId(),
                vinculo.tipoRelacion(),
                vinculo.vigente(),
                AulSql.hora(vinculo.ocurridoEn())));
  }
}
