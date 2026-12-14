package ec.edu.mentora.peo;

import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Isolated schema and Spring transaction for the shared adapter. */
final class OutboxCompartidoPrueba {
  private final DataSource dataSource;
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaction;

  OutboxCompartidoPrueba(PostgreSQLContainer postgres) {
    dataSource =
        new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    jdbc = new JdbcTemplate(dataSource);
    transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    jdbc.execute("create table business_probe (id uuid primary key)");
    jdbc.execute(
        "create table outbox_message (id uuid primary key, topic text not null,"
            + " payload text not null, occurred_at timestamptz not null, published_at timestamptz)");
  }

  void rollback(UUID id, boolean proxy) {
    transaction.executeWithoutResult(
        status -> {
          jdbc.update("insert into business_probe(id) values (?)", id);
          OutboxCompartidoEscritura.append(dataSource, id, proxy);
          throw new IllegalStateException("synthetic rollback");
        });
  }

  void commit(UUID id, boolean proxy) {
    transaction.executeWithoutResult(
        status -> {
          jdbc.update("insert into business_probe(id) values (?)", id);
          OutboxCompartidoEscritura.append(dataSource, id, proxy);
        });
  }

  void falloOutbox(UUID id, boolean proxy) {
    OutboxCompartidoEscritura.append(dataSource, id, proxy);
    transaction.executeWithoutResult(
        status -> {
          jdbc.update("insert into business_probe(id) values (?)", id);
          OutboxCompartidoEscritura.append(dataSource, id, proxy);
        });
  }

  void appendSinTransaccion(UUID id, boolean proxy) {
    OutboxCompartidoEscritura.append(dataSource, id, proxy);
  }

  int businessCount(UUID id) {
    return count("business_probe", id);
  }

  int outboxCount(UUID id) {
    return count("outbox_message", id);
  }

  private int count(String table, UUID id) {
    return java.util.Objects.requireNonNull(
        jdbc.queryForObject("select count(*) from " + table + " where id = ?", Integer.class, id));
  }
}
