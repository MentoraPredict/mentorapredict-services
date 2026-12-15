package ec.edu.mentora.peo;

import java.nio.file.Path;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

class PostgresPorRoles implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:17-alpine")
          .withCopyFileToContainer(
              MountableFile.forHostPath(Path.of("../../infra/local/people-postgres/01-roles.sql")),
              "/docker-entrypoint-initdb.d/01-roles.sql");

  @Override
  public void initialize(ConfigurableApplicationContext contexto) {
    POSTGRES.start();
    TestPropertyValues.of(
            "DB_URL=" + POSTGRES.getJdbcUrl(),
            "DB_USER=peo_app",
            "DB_PASSWORD=peo_app",
            "DB_MIGRATION_USER=peo_migrator",
            "DB_MIGRATION_PASSWORD=peo_migrator")
        .applyTo(contexto);
  }
}
