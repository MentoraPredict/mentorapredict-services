package ec.edu.mentora.content.infrastructure.persistence;

import ec.edu.mentora.content.application.port.out.EventoInboxPort;
import ec.edu.mentora.content.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the processed-event inbox, scoped by tenant. */
@Repository
public class InboxJooqRepository implements EventoInboxPort {

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public InboxJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public boolean intentarMarcar(UUID eventoId) {
    UUID tenantId = TenantContext.require();
    int filas =
        TenantSql.enTenant(dsl, tenantId)
            .execute(
                "insert into cnt.evento_procesado (tenant_id, evento_id)"
                    + " values (?, ?) on conflict (tenant_id, evento_id) do nothing",
                tenantId,
                eventoId);
    return filas == 1;
  }
}
