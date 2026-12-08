package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.ParaleloProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.ParaleloProyectado;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the section projection. */
@Repository
public class JooqParaleloProyeccionRepository implements ParaleloProyeccion {

  private static final String UPSERT =
      "insert into aul.paralelo_local"
          + " (tenant_id, paralelo_id, anio_id, anio_lectivo, nombre, tutor_id)"
          + " values (?, ?, ?, ?, ?, ?)"
          + " on conflict (tenant_id, paralelo_id) do update"
          + " set anio_id = excluded.anio_id, anio_lectivo = excluded.anio_lectivo,"
          + "     nombre = excluded.nombre, tutor_id = excluded.tutor_id,"
          + "     actualizado_en = now()";

  private final DSLContext dsl;

  public JooqParaleloProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void guardar(ParaleloProyectado paralelo) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(
                UPSERT,
                tenantId,
                paralelo.paraleloId(),
                paralelo.anioId(),
                (short) paralelo.anioLectivo(),
                paralelo.nombre(),
                paralelo.tutorId()));
  }
}
