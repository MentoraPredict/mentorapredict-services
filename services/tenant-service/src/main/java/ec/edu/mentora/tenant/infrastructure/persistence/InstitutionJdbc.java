package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.trace.TraceParent;
import ec.edu.mentora.tenant.application.ServiceUnavailableException;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.core.NestedRuntimeException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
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
      throw DatabaseFailures.unavailable();
    }
    return jdbc;
  }

  /** Runs a statement of a table that has no tenant, such as the installation. */
  <T> T outsideTenant(Supplier<T> operation) {
    return DatabaseFailures.reporting(operation);
  }

  <T> T run(UUID institutionId, Supplier<T> operation) {
    TransactionTemplate template = transactions;
    if (template == null) {
      throw DatabaseFailures.unavailable();
    }
    if (!TenantContext.require().equals(institutionId)) {
      throw new IllegalArgumentException("Institution does not match the tenant context");
    }
    return DatabaseFailures.reporting(() -> inTransaction(template, institutionId, operation));
  }

  private <T> T inTransaction(
      TransactionTemplate template, UUID institutionId, Supplier<T> operation) {
    @Nullable T result =
        template.execute(
            status -> {
              establish(institutionId);
              return operation.get();
            });
    if (result == null) {
      throw new IllegalStateException("Transaction returned no result");
    }
    return result;
  }

  private void establish(UUID institutionId) {
    String previous =
        jdbc()
            .queryForObject(
                "select nullif(current_setting('app.tenant_id', true), '')", String.class);
    if (previous != null && !previous.equals(institutionId.toString())) {
      throw new IllegalStateException("Transaction already belongs to another tenant");
    }
    jdbc()
        .queryForObject(
            "select set_config('app.tenant_id', ?, true)", String.class, institutionId.toString());
    TraceParent.current()
        .ifPresent(
            trace ->
                jdbc()
                    .queryForObject(
                        "select set_config('app.traceparent', ?, true)", String.class, trace));
  }

  /** Tells a database that cannot answer from a statement or a use of it that is wrong. */
  private static final class DatabaseFailures {
    private DatabaseFailures() {}

    static <T> T reporting(Supplier<T> work) {
      try {
        return work.get();
      } catch (InvalidDataAccessResourceUsageException | InvalidDataAccessApiUsageException bug) {
        // A statement the database cannot run, or a wrong use of it, does not fix itself.
        throw bug;
      } catch (NestedRuntimeException failure) {
        throw unavailable();
      }
    }

    static ServiceUnavailableException unavailable() {
      return new ServiceUnavailableException("Institution storage is unavailable");
    }
  }
}
