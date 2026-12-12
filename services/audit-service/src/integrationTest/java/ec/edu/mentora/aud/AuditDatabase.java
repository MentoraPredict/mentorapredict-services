package ec.edu.mentora.aud;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.jspecify.annotations.Nullable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * A PostgreSQL container with the roles of the local environment and the migrations applied. The
 * credentials are the ones of {@code infra/local/audit-postgres/01-roles.sql}: a throwaway database
 * that only lives while the tests run.
 */
@SuppressFBWarnings(
    value = "DMI_CONSTANT_DB_PASSWORD",
    justification = "The password belongs to a container that lives as long as the tests.")
final class AuditDatabase {
  static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("audit")
          .withStartupTimeout(Duration.ofMinutes(5))
          .withCopyFileToContainer(
              MountableFile.forHostPath(Path.of("../../infra/local/audit-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  private static final String INSERT =
      "INSERT INTO aud.audit_record (tenant_id, id, kind, origin, producer, producer_sequence,"
          + " actor_type, actor_id, resource_type, resource_id, purpose, result, occurred_at)"
          + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

  private static boolean ready;

  private AuditDatabase() {}

  /** What differs between the records the tests insert. */
  record Row(
      String kind,
      String origin,
      String producer,
      @Nullable Long sequence,
      String actorType,
      UUID actorId,
      String resourceType) {

    static Row reported(long sequence) {
      return new Row(
          "ACCESS", "REPORTED", "people-service", sequence, "USER", UUID.randomUUID(), "STUDENT");
    }
  }

  /** Starts the container and migrates it, once for all the classes of a run. */
  static synchronized void start() {
    if (ready) {
      return;
    }
    POSTGRES.start();
    Flyway.configure()
        .dataSource(POSTGRES.getJdbcUrl(), "aud_migrator", "aud_migrator")
        .locations("classpath:db/migration")
        .load()
        .migrate();
    ready = true;
  }

  /** A session of the application role, with the institution of the request when there is one. */
  static Connection application(@Nullable UUID tenantId) throws SQLException {
    return scoped(
        DriverManager.getConnection(POSTGRES.getJdbcUrl(), "aud_app", "aud_app"), tenantId);
  }

  /** A session of the owner of the tables, which can do what the application role cannot. */
  static Connection owner(@Nullable UUID tenantId) throws SQLException {
    return scoped(
        DriverManager.getConnection(POSTGRES.getJdbcUrl(), "aud_migrator", "aud_migrator"),
        tenantId);
  }

  private static Connection scoped(Connection connection, @Nullable UUID tenantId)
      throws SQLException {
    if (tenantId != null) {
      try (PreparedStatement statement =
          connection.prepareStatement("select set_config('app.tenant_id', ?, false)")) {
        statement.setString(1, tenantId.toString());
        statement.execute();
      }
    }
    return connection;
  }

  static String scalar(Statement statement, String sql) throws SQLException {
    try (ResultSet row = statement.executeQuery(sql)) {
      row.next();
      return row.getString(1);
    }
  }

  static long count(Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      return Long.parseLong(scalar(statement, "select count(*) from aud.audit_record"));
    }
  }

  static int insert(Connection connection, UUID tenantId, UUID eventId, long sequence)
      throws SQLException {
    return insert(connection, tenantId, eventId, Row.reported(sequence));
  }

  static int insert(Connection connection, UUID tenantId, UUID eventId, Row row)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
      statement.setObject(1, tenantId);
      statement.setObject(2, eventId);
      statement.setString(3, row.kind());
      statement.setString(4, row.origin());
      statement.setString(5, row.producer());
      statement.setObject(6, row.sequence());
      statement.setString(7, row.actorType());
      statement.setObject(8, row.actorId());
      statement.setString(9, row.resourceType());
      statement.setObject(10, UUID.randomUUID());
      statement.setString(11, "READ_PROFILE");
      statement.setString(12, "ALLOWED");
      statement.setTimestamp(13, Timestamp.from(Instant.now()));
      return statement.executeUpdate();
    }
  }
}
