package ec.edu.mentora.assignment.infrastructure.persistence;

import ec.edu.mentora.assignment.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.assignment.infrastructure.TenantSql;
import ec.edu.mentora.platform.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** jOOQ adapter of the idempotency ledger of the ASG API. */
@Repository
public class IdempotenciaJooqRepository implements IdempotenciaRepository {

  private static final String RESERVAR =
      "insert into asg.idempotencia (tenant_id, clave, operacion, recurso_id)"
          + " values (?, ?, ?, ?)"
          + " on conflict (tenant_id, clave, operacion) do nothing"
          + " returning recurso_id";
  private static final String BUSCAR =
      "select recurso_id from asg.idempotencia"
          + " where tenant_id = ? and clave = ? and operacion = ?";

  private final DSLContext dsl;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification = "DSLContext is an injected query service, not mutable domain state.")
  public IdempotenciaJooqRepository(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<UUID> reservar(String clave, String operacion, UUID recursoId) {
    UUID tenantId = TenantContext.require();
    return TenantSql.enTransaccion(
        dsl,
        tenantId,
        transaction -> {
          Optional<UUID> reservada =
              transaction
                  .fetchOptional(RESERVAR, tenantId, clave, operacion, recursoId)
                  .map(fila -> fila.get("recurso_id", UUID.class));
          if (reservada.isPresent()) {
            return Optional.<UUID>empty();
          }
          return transaction
              .fetchOptional(BUSCAR, tenantId, clave, operacion)
              .map(fila -> fila.get("recurso_id", UUID.class));
        });
  }
}
