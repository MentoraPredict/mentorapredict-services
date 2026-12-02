package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.MiembroProyeccion;
import ec.edu.mentora.classroom.application.proyeccion.RolMiembro;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the classroom membership projection. */
@Repository
public class JooqMiembroProyeccionRepository implements MiembroProyeccion {

  private static final String ACTIVAR =
      "insert into aul.miembro_aula"
          + " (tenant_id, aula_id, usuario_id, rol, estado, unido_en, retirado_en, nombre_visible)"
          + " values (?, ?, ?, ?, 'ACTIVO', now(), null, ?)"
          + " on conflict (tenant_id, aula_id, usuario_id) do update"
          + " set rol = excluded.rol, estado = 'ACTIVO', retirado_en = null,"
          + "     nombre_visible = coalesce(excluded.nombre_visible,"
          + "                               aul.miembro_aula.nombre_visible),"
          + "     unido_en = case when aul.miembro_aula.estado = 'RETIRADO'"
          + "                     then now() else aul.miembro_aula.unido_en end";

  private static final String RETIRAR =
      "update aul.miembro_aula set estado = 'RETIRADO', retirado_en = now()"
          + " where aula_id = ? and usuario_id = ? and estado = 'ACTIVO'";

  private final DSLContext dsl;

  public JooqMiembroProyeccionRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void activar(UUID aulaId, UUID usuarioId, RolMiembro rol, @Nullable String nombreVisible) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(ACTIVAR, tenantId, aulaId, usuarioId, rol.name(), nombreVisible));
  }

  @Override
  public void retirar(UUID aulaId, UUID usuarioId) {
    UUID tenantId = TenantContext.require();
    AulSql.ejecutar(dsl, tenantId, transaction -> transaction.execute(RETIRAR, aulaId, usuarioId));
  }
}
