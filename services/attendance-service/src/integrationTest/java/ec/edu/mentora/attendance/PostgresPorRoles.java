package ec.edu.mentora.attendance;

import java.nio.file.Path;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** PostgreSQL with the same restricted application and migration roles as the local environment. */
class PostgresPorRoles implements ApplicationContextInitializer<ConfigurableApplicationContext> {

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("attendance")
          .withCopyFileToContainer(
              MountableFile.forHostPath(
                  Path.of("../../infra/local/attendance-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    POSTGRES.start();
    TestPropertyValues.of(
            "DB_URL=" + POSTGRES.getJdbcUrl(),
            "DB_USER=svc_app",
            "DB_PASSWORD=svc_app",
            "DB_MIGRATION_USER=svc_migrator",
            "DB_MIGRATION_PASSWORD=svc_migrator")
        .applyTo(context);
  }
}
