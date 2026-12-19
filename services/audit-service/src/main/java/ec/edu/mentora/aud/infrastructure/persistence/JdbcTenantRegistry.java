package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.port.out.TenantRegistry;
import java.util.List;
import java.util.UUID;

/** The institutions that have records, as the database registered them. */
public final class JdbcTenantRegistry implements TenantRegistry {
  private final TenantJdbc db;

  public JdbcTenantRegistry(TenantJdbc db) {
    this.db = db;
  }

  @Override
  public List<UUID> tenants() {
    return db.runShared(
        () ->
            db.jdbc()
                .query(
                    "select tenant_id from aud.tenant_registry order by tenant_id",
                    (row, n) -> row.getObject("tenant_id", UUID.class)));
  }
}
