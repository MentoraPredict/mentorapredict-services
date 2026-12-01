package ec.edu.mentora.classroom.jooq;

import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.jooq.codegen.GenerationTool;
import org.jooq.meta.jaxb.Configuration;
import org.jooq.meta.jaxb.Database;
import org.jooq.meta.jaxb.Generator;
import org.jooq.meta.jaxb.Jdbc;
import org.jooq.meta.jaxb.Target;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Regenerates the jOOQ classes of the AUL schema.
 *
 * <p>It starts a PostgreSQL 16 container with the same roles as the integration tests, applies the
 * Flyway migration and runs the jOOQ generator into {@code src/jooq/java}. Docker has to be
 * available; the result is committed so a normal build never needs a database.
 *
 * <pre>{@code
 * ./gradlew :services:classroom-service:generateJooq
 * }</pre>
 */
public final class AulJooqGenerator {

  private static final String ROLES_SCRIPT = "../../infra/local/classroom-postgres/01-roles.sql";
  private static final String MIGRATIONS = "src/main/resources/db/migration";
  private static final String OUTPUT = "src/jooq/java";
  private static final String PACKAGE = "ec.edu.mentora.classroom.infrastructure.persistence.jooq";

  private AulJooqGenerator() {}

  public static void main(String[] args) throws Exception {
    // AUL_JOOQ_URL lets a CI job or a developer reuse a PostgreSQL instance instead of starting a
    // container (for example through an SSH tunnel to the Docker host). The default is Docker.
    String externalUrl = System.getenv("AUL_JOOQ_URL");
    if (externalUrl != null && !externalUrl.isBlank()) {
      String user = environmentOrDefault("AUL_JOOQ_USER", "svc_migrator");
      String password = environmentOrDefault("AUL_JOOQ_PASSWORD", "svc_migrator");
      migrate(externalUrl, user, password);
      generate(externalUrl, user, password);
      return;
    }

    PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("classroom")
            .withCopyFileToContainer(
                MountableFile.forHostPath(Path.of(ROLES_SCRIPT)),
                "/docker-entrypoint-initdb.d/01-roles.sql");
    postgres.start();
    try {
      migrate(postgres.getJdbcUrl(), "svc_migrator", "svc_migrator");
      generate(postgres.getJdbcUrl(), "svc_migrator", "svc_migrator");
    } finally {
      postgres.stop();
    }
  }

  private static String environmentOrDefault(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }

  private static void migrate(String url, String user, String password) {
    Flyway.configure()
        .dataSource(url, user, password)
        .schemas("aul")
        .defaultSchema("aul")
        .locations("filesystem:" + MIGRATIONS)
        .load()
        .migrate();
  }

  private static void generate(String url, String user, String password) throws Exception {
    GenerationTool.generate(
        new Configuration()
            .withJdbc(
                new Jdbc()
                    .withDriver("org.postgresql.Driver")
                    .withUrl(url)
                    .withUser(user)
                    .withPassword(password))
            .withGenerator(
                new Generator()
                    .withDatabase(
                        new Database()
                            .withInputSchema("aul")
                            .withExcludes("flyway_schema_history"))
                    .withTarget(new Target().withPackageName(PACKAGE).withDirectory(OUTPUT))));
  }
}
