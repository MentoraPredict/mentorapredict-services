package ec.edu.mentora.attendance;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL with the same restricted application and migration roles as the local environment. */
class PostgresPorRoles implements ApplicationContextInitializer<ConfigurableApplicationContext> {

  private static final PostgreSQLContainer POSTGRES =
      new PostgreSQLContainer("postgres:16-alpine")
          .withDatabaseName("attendance")
          .withInitScript("attendance-roles.sql");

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
