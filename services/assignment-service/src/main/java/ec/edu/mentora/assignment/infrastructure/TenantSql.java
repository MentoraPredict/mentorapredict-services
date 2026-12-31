package ec.edu.mentora.assignment.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/**
 * Binds the tenant of the request to the PostgreSQL transaction so the row-level-security policies
 * of the {@code asg} schema can read {@code app.tenant_id}.
 */
public final class TenantSql {

  private TenantSql() {}

  public static DSLContext enTenant(DSLContext dsl, UUID tenantId) {
    dsl.execute("select set_config('app.tenant_id', ?, true)", tenantId.toString());
    return dsl;
  }

  public static <T> T enTransaccion(
      DSLContext dsl, UUID tenantId, Function<DSLContext, T> trabajo) {
    return dsl.transactionResult(
        configuration -> {
          DSLContext transaction = DSL.using(configuration);
          enTenant(transaction, tenantId);
          return trabajo.apply(transaction);
        });
  }

  /** Business time ready to bind with {@code cast(? as timestamptz)}. */
  public static OffsetDateTime hora(Instant instante) {
    return OffsetDateTime.ofInstant(instante, ZoneOffset.UTC);
  }
}
