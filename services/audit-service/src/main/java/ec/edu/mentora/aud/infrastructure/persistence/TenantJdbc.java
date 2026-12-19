package ec.edu.mentora.aud.infrastructure.persistence;

import ec.edu.mentora.aud.application.ServiceUnavailableException;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.trace.TraceParent;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs the statements of one operation in one transaction and tells the database which institution
 * they are for, so row-level security applies to every one of them. The institution is the one in
 * {@link TenantContext}; nothing here chooses it.
 *
 * <p>The database is looked up on first use: a service that started without one still answers its
 * probes, and every operation that needs the database reports that it is unavailable.
 */
public final class TenantJdbc {
  private final ObjectProvider<DataSource> dataSources;
  private final ObjectProvider<PlatformTransactionManager> transactionManagers;
  private @Nullable JdbcTemplate jdbc;
  private @Nullable TransactionTemplate transactions;

  public TenantJdbc(
      ObjectProvider<DataSource> dataSources,
      ObjectProvider<PlatformTransactionManager> transactionManagers) {
    this.dataSources = dataSources;
    this.transactionManagers = transactionManagers;
  }

  synchronized JdbcTemplate jdbc() {
    initialize();
    JdbcTemplate template = jdbc;
    if (template == null) {
      throw new ServiceUnavailableException("The service has no database");
    }
    return template;
  }

  /** The institution of the current operation. */
  UUID tenant() {
    return TenantContext.require();
  }

  /** Runs the operation as the institution of the context. */
  <T> T run(Supplier<T> operation) {
    UUID tenant = TenantContext.require();
    JdbcTemplate template = jdbc();
    return inTransaction(
        () -> {
          template.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          TraceParent.current()
              .ifPresent(
                  trace ->
                      template.queryForObject(
                          "select set_config('app.traceparent', ?, true)", String.class, trace));
          return operation.get();
        });
  }

  /** Runs the operation for tables that hold no institution data and have no row security. */
  <T> T runShared(Supplier<T> operation) {
    jdbc();
    return inTransaction(operation);
  }

  private synchronized void initialize() {
    if (jdbc != null) {
      return;
    }
    DataSource dataSource = dataSources.getIfAvailable();
    PlatformTransactionManager manager = transactionManagers.getIfAvailable();
    if (dataSource != null && manager != null) {
      jdbc = new JdbcTemplate(dataSource);
      transactions = new TransactionTemplate(manager);
    }
  }

  private synchronized @Nullable TransactionTemplate transactions() {
    return transactions;
  }

  private <T> T inTransaction(Supplier<T> operation) {
    TransactionTemplate template = transactions();
    if (template == null) {
      throw new ServiceUnavailableException("The service has no database");
    }
    try {
      @Nullable T result = template.execute(status -> operation.get());
      if (result == null) {
        throw new IllegalStateException("The transaction returned no result");
      }
      return result;
    } catch (TransientDataAccessException | DataAccessResourceFailureException failure) {
      throw new ServiceUnavailableException(
          "The database could not complete the operation", failure);
    }
  }
}
