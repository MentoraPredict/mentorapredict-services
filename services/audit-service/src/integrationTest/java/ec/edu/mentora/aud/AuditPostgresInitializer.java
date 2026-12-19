package ec.edu.mentora.aud;

import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Starts a real PostgreSQL container using the same role setup as the local environment. */
final class AuditPostgresInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  @Override
  public void initialize(ConfigurableApplicationContext context) {
    AuditDatabase.start();
    TestPropertyValues.of(
            "DB_URL=" + AuditDatabase.POSTGRES.getJdbcUrl(),
            "DB_USER=aud_app",
            "DB_PASSWORD=aud_app",
            "DB_MIGRATION_USER=aud_migrator",
            "DB_MIGRATION_PASSWORD=aud_migrator")
        .applyTo(context);
  }
}
