package ec.edu.mentora.aca;

import org.flywaydb.core.Flyway;

/** Runs database migrations without starting the application or accepting traffic. */
public final class FlywayStandalone {
  private FlywayStandalone() {}

  public static void main(String[] args) {
    String url = required("DB_MIGRATION_URL");
    if (!url.matches(
        "jdbc:postgresql://[a-z0-9.-]+:[0-9]{1,5}/academic\\?sslmode=verify-full&sslrootcert=/work/module-b-rds-ca\\.pem")) {
      throw new IllegalArgumentException("Verified PostgreSQL TLS is required");
    }
    Flyway.configure()
        .dataSource(url, required("DB_MIGRATION_USER"), required("DB_MIGRATION_PASSWORD"))
        .locations("classpath:db/aca-fresh", "classpath:db/aca-common")
        .cleanDisabled(true)
        .validateMigrationNaming(true)
        .load()
        .migrate();
  }

  private static String required(String name) {
    String value = System.getenv(name);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Missing migration configuration: " + name);
    }
    return value;
  }
}
