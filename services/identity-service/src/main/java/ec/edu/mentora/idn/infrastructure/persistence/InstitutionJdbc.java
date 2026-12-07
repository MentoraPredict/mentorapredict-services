package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.core.NestedRuntimeException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Joins a JDBC transaction and establishes the same tenant for every statement in it. */
public final class InstitutionJdbc {
  private final @Nullable JdbcTemplate jdbc;
  private final @Nullable TransactionTemplate transactions;

  public InstitutionJdbc(DataSource dataSource, PlatformTransactionManager transactionManager) {
    jdbc = new JdbcTemplate(dataSource);
    transactions = new TransactionTemplate(transactionManager);
  }

  private InstitutionJdbc() {
    jdbc = null;
    transactions = null;
  }

  /** For a service that started without a database: every operation reports it is down. */
  static InstitutionJdbc withoutDatabase() {
    return new InstitutionJdbc();
  }

  JdbcTemplate jdbc() {
    if (jdbc == null) {
      throw unavailable();
    }
    return jdbc;
  }

  <T> T run(UUID institutionId, Supplier<T> operation) {
    if (transactions == null) {
      throw unavailable();
    }
    if (!TenantContext.require().equals(institutionId)) {
      throw new IllegalArgumentException("Institution does not match the tenant context");
    }
    try {
      @Nullable T result =
          transactions.execute(
              status -> {
                String previous =
                    jdbc()
                        .queryForObject(
                            "select nullif(current_setting('app.tenant_id', true), '')",
                            String.class);
                if (previous != null && !previous.equals(institutionId.toString())) {
                  throw new IllegalStateException("Transaction already belongs to another tenant");
                }
                jdbc()
                    .queryForObject(
                        "select set_config('app.tenant_id', ?, true)",
                        String.class,
                        institutionId.toString());
                return operation.get();
              });
      if (result == null) {
        throw new IllegalStateException("Transaction returned no result");
      }
      return result;
    } catch (NestedRuntimeException unavailable) {
      throw unavailable();
    }
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("Institution storage is unavailable");
  }
}
