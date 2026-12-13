package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.HorarioProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.HorarioProyectado;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

/** jOOQ adapter of the schedule projection. The blocks are stored as JSON. */
@Repository
public class JooqHorarioProyeccionRepository implements HorarioProyeccion {

  private static final String INSERT =
      "insert into aul.horario_local (tenant_id, paralelo_id, version, bloques)"
          + " values (?, ?, ?, cast(? as jsonb))"
          + " on conflict do nothing";

  private final DSLContext dsl;
  private final ObjectMapper mapper;

  public JooqHorarioProyeccionRepository(DSLContext dsl, ObjectMapper mapper) {
    this.dsl = dsl;
    this.mapper = mapper;
  }

  @Override
  public void guardar(HorarioProyectado horario) {
    UUID tenantId = TenantContext.require();
    String bloques = mapper.writeValueAsString(horario.bloques());
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(
                INSERT, tenantId, horario.paraleloId(), horario.version(), bloques));
  }
}
