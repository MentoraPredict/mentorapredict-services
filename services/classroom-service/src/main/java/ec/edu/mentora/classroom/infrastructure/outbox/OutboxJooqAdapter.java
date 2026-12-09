package ec.edu.mentora.classroom.infrastructure.outbox;

import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.OutboxEvent;
import ec.edu.mentora.classroom.infrastructure.persistence.aul.AulSql;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * jOOQ adapter of the transactional outbox.
 *
 * <p>The row is written in the transaction of the change that produced it. The same transaction
 * records the tenant in the routing table, so the scheduled relay can discover the institutions
 * that have pending events without needing to read the RLS-protected outbox first.
 */
@Repository
class OutboxJooqAdapter implements EventoOutboxPort {

  private static final String INSERTAR =
      "insert into aul.outbox"
          + " (tenant_id, id, agregado_tipo, agregado_id, evento_tipo, topico, correlation_id,"
          + "  payload, ocurrido_en)"
          + " values (?, ?, ?, ?, ?, ?, ?, cast(? as jsonb), cast(? as timestamptz))";

  private static final String REGISTRAR_TENANT =
      "insert into aul.outbox_tenant (tenant_id) values (?) on conflict do nothing";

  private final DSLContext dsl;
  private final ObjectMapper mapper;

  OutboxJooqAdapter(DSLContext dsl, ObjectMapper mapper) {
    this.dsl = dsl;
    this.mapper = mapper;
  }

  @Override
  public void guardar(OutboxEvent evento) {
    String payload = serializar(evento);
    UUID tenantId = evento.tenantId();
    AulSql.ejecutar(
        dsl,
        tenantId,
        transaction -> {
          transaction.execute(
              INSERTAR,
              tenantId,
              evento.id(),
              evento.agregadoTipo(),
              evento.agregadoId(),
              evento.tipo(),
              evento.topico(),
              evento.correlationId(),
              payload,
              AulSql.hora(evento.ocurridoEn()));
          transaction.execute(REGISTRAR_TENANT, tenantId);
        });
  }

  private String serializar(OutboxEvent evento) {
    try {
      return mapper.writeValueAsString(evento.datos());
    } catch (JacksonException exception) {
      throw new IllegalStateException("Could not serialize the outbox event", exception);
    }
  }
}
