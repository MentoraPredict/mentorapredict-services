package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.PersonaProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.PersonaProyectada;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the person projection. */
@Repository
public class JooqPersonaProyeccionRepository implements PersonaProyeccion {

  private static final String UPSERT =
      "insert into aul.persona_local (tenant_id, persona_id, nombre_visible, version)"
          + " values (?, ?, ?, ?)"
          + " on conflict (tenant_id, persona_id) do update"
          + " set nombre_visible = excluded.nombre_visible,"
          + "     version = excluded.version, actualizado_en = now()"
          + " where excluded.version > aul.persona_local.version";

  private static final String RENOMBRAR_MIEMBROS =
      "update aul.miembro_aula set nombre_visible = ?"
          + " where usuario_id = ? and nombre_visible is distinct from ?";

  private final DSLContext dsl;

  public JooqPersonaProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void guardar(PersonaProyectada persona) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction -> {
          int aplicado =
              transaction.execute(
                  UPSERT,
                  tenantId,
                  persona.personaId(),
                  persona.nombreVisible(),
                  persona.version());
          if (aplicado == 1) {
            transaction.execute(
                RENOMBRAR_MIEMBROS,
                persona.nombreVisible(),
                persona.personaId(),
                persona.nombreVisible());
          }
        });
  }
}
