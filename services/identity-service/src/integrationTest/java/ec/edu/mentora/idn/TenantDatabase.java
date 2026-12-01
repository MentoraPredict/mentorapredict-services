package ec.edu.mentora.idn;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Test support: runs code with or without the institution of the request and of the database. */
final class TenantDatabase {
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;

  TenantDatabase(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
    this.jdbc = jdbc;
    this.transaction = new TransactionTemplate(transactionManager);
  }

  /** Runs the action as a request of the institution, as the application sets it. */
  <T> T withTenantContext(UUID tenant, Supplier<T> action) {
    TenantContext.set(tenant);
    try {
      return action.get();
    } finally {
      TenantContext.clear();
    }
  }

  /** Runs the action in a transaction that has no institution set in the database. */
  void inTransaction(Runnable action) {
    transaction.executeWithoutResult(status -> action.run());
  }

  /** Runs the action in a transaction whose database setting is the institution. */
  <T> T asTenant(UUID tenant, Supplier<T> action) {
    return Objects.requireNonNull(
        transaction.execute(
            status -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return action.get();
            }));
  }

  /** Counts the links of a person that the current transaction can see. */
  long countLinks(UUID person) {
    return Objects.requireNonNull(
        jdbc.queryForObject(
            "select count(*) from idn.institution_users where person_id = ?", Long.class, person));
  }

  /** Inserts a row directly, to check the database policy without the repository. */
  int insertRow(UUID tenant) {
    return jdbc.update(
        """
        insert into idn.institution_users (tenant_id, person_id, keycloak_user_id)
        values (?, gen_random_uuid(), gen_random_uuid())
        """,
        tenant);
  }
}
