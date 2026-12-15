package ec.edu.mentora.peo;

import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Tenant-scoped database queries shared by the atomicity scenarios. */
abstract class AtomicidadPeoConsultas {
  @Autowired private TransactionTemplate transaction;
  @Autowired private JdbcTemplate jdbc;

  TransactionTemplate transaction() {
    return transaction;
  }

  boolean personExists(UUID tenant, UUID id) {
    return Boolean.TRUE.equals(
        transaction.execute(
            status -> {
              setTenant(tenant);
              return Objects.requireNonNull(
                      jdbc.queryForObject(
                          "select count(*) from persona where id = ?", Integer.class, id))
                  == 1;
            }));
  }

  int personCount(UUID tenant) {
    return Objects.requireNonNull(
        transaction.execute(
            status -> {
              setTenant(tenant);
              return Objects.requireNonNull(
                  jdbc.queryForObject("select count(*) from persona", Integer.class));
            }));
  }

  private void setTenant(UUID tenant) {
    jdbc.queryForObject(
        "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
  }
}
