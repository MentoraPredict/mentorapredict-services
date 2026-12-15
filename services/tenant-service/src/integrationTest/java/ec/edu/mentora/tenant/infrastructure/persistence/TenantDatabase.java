package ec.edu.mentora.tenant.infrastructure.persistence;

import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** PostgreSQL with the restricted roles of the service and its migrations. */
final class TenantDatabase implements AutoCloseable {
  private final PostgreSQLContainer postgres =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("tenant")
          .withCopyFileToContainer(
              MountableFile.forHostPath(Path.of("../../infra/local/tenant-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  void start() {
    postgres.start();
    Flyway.configure()
        .dataSource(postgres.getJdbcUrl(), "ten_migrator", "ten_migrator")
        .locations("classpath:db/migration")
        .load()
        .migrate();
  }

  /** The restricted role the service runs with: row level security applies to it. */
  InstitutionJdbc application() {
    return connectedAs("ten_app");
  }

  /** The owner of the tables, for what the application may not do. */
  InstitutionJdbc owner() {
    return connectedAs("ten_migrator");
  }

  private InstitutionJdbc connectedAs(String role) {
    var source = new DriverManagerDataSource(postgres.getJdbcUrl(), role, role);
    return new InstitutionJdbc(source, new DataSourceTransactionManager(source));
  }

  @Override
  public void close() {
    postgres.stop();
  }
}
