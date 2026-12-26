package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.CuarentenaRepository;
import ec.edu.mentora.content.domain.Cuarentena;
import ec.edu.mentora.content.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the quarantine history. */
@Repository
public class CuarentenaJooqRepository implements CuarentenaRepository {

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public CuarentenaJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public void guardar(Cuarentena cuarentena) {
    UUID tenantId = TenantContext.require();
    if (!cuarentena.tenantId().equals(tenantId)) {
      throw new IllegalArgumentException(
          "The quarantine record does not belong to the request tenant");
    }
    TenantSql.enTenant(dsl, tenantId)
        .execute(
            "insert into cnt.cuarentena (tenant_id, id, contenido_id, archivo_id, motivo,"
                + " origen_evento_id, estado, creada_en)"
                + " values (?, ?, ?, ?, ?, ?, 'ACTIVA', cast(? as timestamptz))",
            cuarentena.tenantId(),
            cuarentena.id(),
            cuarentena.contenidoId(),
            cuarentena.archivoId(),
            cuarentena.motivo(),
            cuarentena.origenEventoId(),
            TenantSql.hora(cuarentena.creadaEn()));
  }

  @Override
  public boolean tieneActiva(UUID contenidoId, UUID archivoId) {
    UUID tenantId = TenantContext.require();
    Record fila =
        TenantSql.enTenant(dsl, tenantId)
            .fetchOne(
                "select 1 as existe from cnt.cuarentena"
                    + " where tenant_id = ? and contenido_id = ? and archivo_id = ?"
                    + " and estado = 'ACTIVA' limit 1",
                tenantId,
                contenidoId,
                archivoId);
    return fila != null;
  }
}
