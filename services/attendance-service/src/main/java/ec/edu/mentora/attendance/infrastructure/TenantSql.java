package ec.edu.mentora.attendance.infrastructure;

import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Binds the request tenant to the PostgreSQL transaction.
 *
 * <p>The row-level-security policies of the attendance schema read {@code app.tenant_id}. It is set
 * transaction-local right before an RLS-protected statement, using the tenant already resolved in
 * the application context.
 */
public final class TenantSql {

  private TenantSql() {}

  public static DSLContext enTenant(DSLContext sql, UUID tenantId) {
    sql.execute("select set_config('app.tenant_id', ?, true)", tenantId.toString());
    return sql;
  }
}
