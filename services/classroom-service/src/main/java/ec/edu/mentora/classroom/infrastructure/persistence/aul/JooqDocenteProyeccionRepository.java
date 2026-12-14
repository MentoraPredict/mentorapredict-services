package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.DocenteProyeccion;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the titular teacher of a classroom. */
@Repository
public class JooqDocenteProyeccionRepository implements DocenteProyeccion {

  private static final String DEGRADAR =
      "update aul.docente_aula set titular = false"
          + " where aula_id = ? and docente_id <> ? and titular";

  private static final String UPSERT =
      "insert into aul.docente_aula (tenant_id, aula_id, docente_id, titular)"
          + " values (?, ?, ?, true)"
          + " on conflict (tenant_id, aula_id, docente_id) do update"
          + " set titular = true, asignado_en = now()";

  private final DSLContext dsl;

  public JooqDocenteProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void asignarTitular(UUID aulaId, UUID docenteId) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction -> {
          transaction.execute(DEGRADAR, aulaId, docenteId);
          transaction.execute(UPSERT, tenantId, aulaId, docenteId);
        });
  }
}
