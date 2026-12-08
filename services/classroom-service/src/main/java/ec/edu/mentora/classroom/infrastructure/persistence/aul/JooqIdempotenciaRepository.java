package ec.edu.mentora.classroom.infrastructure.persistence.aul;

import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * jOOQ adapter of the idempotency ledger.
 *
 * <p>The reservation is inserted in the same transaction as the resource. A failed request rolls
 * both back, so the client can retry with the same key; a committed request leaves the key pointing
 * at the resource it produced.
 */
@Repository
public class JooqIdempotenciaRepository implements IdempotenciaRepository {

  private static final String RESERVAR =
      "insert into aul.idempotencia (tenant_id, clave, operacion, recurso_id)"
          + " values (?, ?, ?, ?)"
          + " on conflict (tenant_id, clave, operacion) do nothing"
          + " returning recurso_id";

  private static final String BUSCAR =
      "select recurso_id from aul.idempotencia"
          + " where tenant_id = ? and clave = ? and operacion = ?";

  private final DSLContext dsl;

  public JooqIdempotenciaRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<UUID> reservar(String clave, String operacion, UUID recursoId) {
    UUID tenantId = TenantContext.require();
    return AulSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          Optional<UUID> reservada =
              transaction
                  .fetchOptional(RESERVAR, tenantId, clave, operacion, recursoId)
                  .map(record -> record.get("recurso_id", UUID.class));
          if (reservada.isPresent()) {
            return Optional.empty();
          }
          return transaction
              .fetchOptional(BUSCAR, tenantId, clave, operacion)
              .map(record -> record.get("recurso_id", UUID.class));
        });
  }
}
