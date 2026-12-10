package ec.edu.mentora.attendance.infrastructure.persistence;

import ec.edu.mentora.attendance.application.evento.ConsumidorAtt;
import ec.edu.mentora.attendance.application.evento.EventoCabecera;
import ec.edu.mentora.attendance.application.port.out.RegistroEventos;
import ec.edu.mentora.attendance.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the inbox: one row per consumer and event, so a redelivery is a no-op. */
@Repository
public class JooqRegistroEventos implements RegistroEventos {

  private static final String INSERT =
      "insert into inbox (tenant_id, event_id, consumer, received_at)"
          + " values (?, ?, ?, cast(? as timestamptz)) on conflict do nothing";

  private final DSLContext sql;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public JooqRegistroEventos(DSLContext sql) {
    this.sql = sql;
  }

  @Override
  public boolean registrar(EventoCabecera cabecera, ConsumidorAtt consumidor) {
    UUID tenantId = TenantContext.require();
    int inserted =
        TenantSql.enTenant(sql, tenantId)
            .execute(INSERT, tenantId, cabecera.id(), consumidor.clave(), cabecera.ocurridoEn());
    return inserted == 1;
  }
}
