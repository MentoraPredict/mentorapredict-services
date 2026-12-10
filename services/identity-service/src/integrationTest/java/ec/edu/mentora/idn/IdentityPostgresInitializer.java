package ec.edu.mentora.idn;

import java.nio.file.Path;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Starts a real PostgreSQL container using the same role setup as the local environment. */
final class IdentityPostgresInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withDatabaseName("identity")
          .withCopyFileToContainer(
              MountableFile.forHostPath(
                  Path.of("../../infra/local/identity-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  @Override
  public void initialize(ConfigurableApplicationContext context) {
    POSTGRES.start();
    TestPropertyValues.of(
            "DB_URL=" + POSTGRES.getJdbcUrl(),
            "DB_USER=idn_app",
            "DB_PASSWORD=idn_app",
            "DB_MIGRATION_USER=idn_migrator",
            "DB_MIGRATION_PASSWORD=idn_migrator")
        .applyTo(context);
  }
}
