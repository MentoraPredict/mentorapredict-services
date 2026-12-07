package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;
import ec.edu.mentora.classroom.application.port.out.RegistroEventos;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the inbox: one row per consumer and event, so a redelivery is a no-op. */
@Repository
public class JooqInboxRepository implements RegistroEventos {

  private static final String INSERT =
      "insert into aul.inbox (tenant_id, mensaje_id, consumidor) values (?, ?, ?)"
          + " on conflict do nothing";

  private final DSLContext dsl;

  public JooqInboxRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public boolean registrar(EventoCabecera cabecera, ConsumidorAul consumidor) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction ->
            transaction.execute(INSERT, tenantId, cabecera.id(), consumidor.clave()) == 1);
  }
}
