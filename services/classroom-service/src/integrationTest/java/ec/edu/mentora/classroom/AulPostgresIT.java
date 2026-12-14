package ec.edu.mentora.classroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.classroom.application.port.out.AulaRepository;
import ec.edu.mentora.classroom.domain.Aula;
import ec.edu.mentora.classroom.domain.EstadoAula;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ContextConfiguration;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Integration checks of the AUL schema against PostgreSQL 16 with the real roles and RLS. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
@ContextConfiguration(initializers = AulPostgresIT.PostgresInitializer.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AulPostgresIT {

  private static final UUID TENANT_A = UUID.fromString("0190f2b4-0000-7000-8000-00000000aa01");
  private static final UUID TENANT_B = UUID.fromString("0190f2b4-0000-7000-8000-00000000aa02");
  private static final UUID DOCENTE = UUID.fromString("0190f2b4-0000-7000-8000-00000000dd01");
  private static final UUID PARALELO = UUID.fromString("0190f2b4-0000-7000-8000-00000000cc01");
  private static final UUID ASIGNATURA = UUID.fromString("0190f2b4-0000-7000-8000-00000000ee01");
  private static final List<String> TABLAS =
      List.of(
          "aula",
          "miembro_aula",
          "unidad",
          "anuncio",
          "actividad_calendario",
          "actividad_aula",
          "actividad_hora",
          "enlace_videollamada",
          "outbox",
          "inbox",
          "persona_local",
          "estudiante_paralelo_local",
          "docente_aula",
          "periodo_local",
          "paralelo_local",
          "representante_estudiante",
          "horario_local",
          "idempotencia",
          "outbox_tenant",
          "actividad_tenant");

  @Autowired private JdbcTemplate jdbc;
  @Autowired private Flyway flyway;
  @Autowired private AulaRepository repository;

  @AfterEach
  void clearTenant() {
    TenantContext.clear();
  }

  @Test
  @Order(1)
  void migratesACleanDatabase() {
    // Flyway records the schema creation with a null version; only versioned migrations count.
    assertThat(appliedVersions()).containsExactly("1", "2", "3", "4");
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(jdbc.queryForObject("select to_regnamespace('aul') is not null", Boolean.class))
        .isTrue();
    assertThat(
            jdbc.queryForList(
                "select tablename from pg_tables where schemaname = 'aul'", String.class))
        .containsAll(TABLAS);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_policies where schemaname = 'aul'", Integer.class))
        .isEqualTo(18);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_indexes"
                    + " where schemaname = 'aul' and indexname = 'ix_anuncio_aula'",
                Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_constraint"
                    + " where conname = 'uq_aula_paralelo_asignatura'",
                Integer.class))
        .isEqualTo(1);
  }

  @Test
  @Order(2)
  void uniquenessBlocksADuplicateClassroom() {
    UUID paralelo = UUID.randomUUID();
    UUID asignatura = UUID.randomUUID();
    insertAula(TENANT_A, UUID.randomUUID(), "DUP-1A", paralelo, asignatura);

    assertThatThrownBy(
            () -> insertAula(TENANT_A, UUID.randomUUID(), "DUP-1A-OTHER", paralelo, asignatura))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_aula_paralelo_asignatura");
  }

  @Test
  @Order(3)
  void rowLevelSecurityHidesAnotherTenant() {
    insertAula(TENANT_A, UUID.randomUUID(), "RLS-1A", UUID.randomUUID(), UUID.randomUUID());

    assertThat(countAulas(TENANT_A)).isPositive();
    assertThat(countAulas(TENANT_B)).isZero();
    assertThatThrownBy(
            () ->
                inTenant(
                    TENANT_B,
                    connection ->
                        insertAulaRow(connection, TENANT_A, UUID.randomUUID(), "CROSS-TENANT")))
        .isInstanceOf(DataAccessException.class)
        .rootCause()
        .isInstanceOf(SQLException.class)
        .hasMessageContaining("row-level security");
  }

  @Test
  @Order(4)
  void queriesByAulaIdUseAnIndexWithoutSequentialScan() {
    UUID target = UUID.randomUUID();
    UUID other = UUID.randomUUID();
    insertAula(TENANT_A, target, "IDX-TARGET", UUID.randomUUID(), UUID.randomUUID());
    insertAula(TENANT_A, other, "IDX-OTHER", UUID.randomUUID(), UUID.randomUUID());
    insertAnuncios(TENANT_A, target, 200);
    insertAnuncios(TENANT_A, other, 9_800);
    analyzeAnuncios();

    String plan =
        asTenant(TENANT_A, connection -> explainAnunciosByAula(connection, target))
            .toLowerCase(Locale.ROOT);
    assertThat(plan).contains("index").doesNotContain("seq scan");
  }

  @Test
  @Order(5)
  void repositoryWritesAndReadsOnlyTheCurrentTenant() {
    Aula aula =
        new Aula(
            UUID.randomUUID(),
            2026,
            PARALELO,
            ASIGNATURA,
            DOCENTE,
            "Física 2A",
            "FIS-2A-2026",
            EstadoAula.ACTIVA,
            Instant.parse("2026-09-01T12:00:00Z"),
            Instant.parse("2026-09-01T12:00:00Z"));

    TenantContext.set(TENANT_A);
    repository.save(aula);

    assertThat(repository.findById(aula.id())).contains(aula);
    TenantContext.set(TENANT_B);
    assertThat(repository.findById(aula.id())).isEmpty();
  }

  @Test
  @Order(6)
  void demoSeedIsIdempotentAndStaysInItsTenant() throws SQLException {
    DataSource migrationDataSource = flyway.getConfiguration().getDataSource();
    ClassPathResource seed = new ClassPathResource("db/seed/R__aul_demo_data.sql");
    // The seed is a repeatable migration: running it twice must not fail or duplicate its rows.
    try (Connection connection = migrationDataSource.getConnection()) {
      ScriptUtils.executeSqlScript(connection, seed);
      ScriptUtils.executeSqlScript(connection, seed);
    }

    UUID demo = UUID.fromString("0190f2b4-0000-7000-8000-000000000001");
    assertThat(countAulas(demo)).isEqualTo(2);
    assertThat(countAulas(TENANT_B)).isZero();
  }

  @Test
  @Order(7)
  void rollbackLeavesTheSchemaAsItWas() throws SQLException {
    DataSource migrationDataSource = flyway.getConfiguration().getDataSource();
    try (Connection connection = migrationDataSource.getConnection()) {
      ScriptUtils.executeSqlScript(connection, new ClassPathResource("db/rollback/U1__aul.sql"));
    }
    assertThat(jdbc.queryForObject("select to_regnamespace('aul') is null", Boolean.class))
        .isTrue();

    flyway.migrate();
    assertThat(jdbc.queryForObject("select to_regnamespace('aul') is not null", Boolean.class))
        .isTrue();
    assertThat(flyway.info().pending()).isEmpty();
  }

  /** Versioned migrations applied to the schema, without Flyway's schema-creation marker. */
  private List<String> appliedVersions() {
    return Arrays.stream(flyway.info().applied())
        .map(MigrationInfo::getVersion)
        .filter(Objects::nonNull)
        .map(MigrationVersion::getVersion)
        .toList();
  }

  private void insertAula(UUID tenant, UUID id, String codigo, UUID paralelo, UUID asignatura) {
    inTenant(
        tenant, connection -> insertAulaRow(connection, tenant, id, codigo, paralelo, asignatura));
  }

  private static void insertAulaRow(Connection connection, UUID tenant, UUID id, String codigo)
      throws SQLException {
    insertAulaRow(connection, tenant, id, codigo, PARALELO, ASIGNATURA);
  }

  private static void insertAulaRow(
      Connection connection, UUID tenant, UUID id, String codigo, UUID paralelo, UUID asignatura)
      throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "insert into aul.aula (tenant_id, id, anio_lectivo, paralelo_id, asignatura_id,"
                + " docente_id, nombre, codigo) values (?, ?, 2026, ?, ?, ?, ?, ?)")) {
      statement.setObject(1, tenant);
      statement.setObject(2, id);
      statement.setObject(3, paralelo);
      statement.setObject(4, asignatura);
      statement.setObject(5, DOCENTE);
      statement.setString(6, "Aula " + codigo);
      statement.setString(7, codigo);
      statement.executeUpdate();
    }
  }

  private int countAulas(UUID tenant) {
    return asTenant(
        tenant,
        connection -> {
          try (Statement statement = connection.createStatement();
              ResultSet result = statement.executeQuery("select count(*) from aul.aula")) {
            result.next();
            return result.getInt(1);
          }
        });
  }

  private void insertAnuncios(UUID tenant, UUID aulaId, int count) {
    inTenant(
        tenant,
        connection -> {
          try (PreparedStatement statement =
              connection.prepareStatement(
                  "insert into aul.anuncio (tenant_id, id, aula_id, autor_id, titulo, contenido)"
                      + " select ?, gen_random_uuid(), ?, ?, 'Anuncio ' || g, 'Contenido ' || g"
                      + " from generate_series(1, ?) g")) {
            statement.setObject(1, tenant);
            statement.setObject(2, aulaId);
            statement.setObject(3, DOCENTE);
            statement.setInt(4, count);
            statement.executeUpdate();
          }
        });
  }

  private void analyzeAnuncios() {
    try (Connection connection = flyway.getConfiguration().getDataSource().getConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("analyze aul.anuncio");
    } catch (SQLException exception) {
      throw new IllegalStateException("Could not analyze aul.anuncio", exception);
    }
  }

  private static String explainAnunciosByAula(Connection connection, UUID aulaId)
      throws SQLException {
    try (PreparedStatement statement =
        connection.prepareStatement(
            "explain (format json) select id from aul.anuncio where aula_id = ?")) {
      statement.setObject(1, aulaId);
      try (ResultSet result = statement.executeQuery()) {
        result.next();
        return result.getString(1);
      }
    }
  }

  /** Runs a write inside a transaction with app.tenant_id set for RLS. */
  private void inTenant(UUID tenant, TenantAction action) {
    asTenant(
        tenant,
        connection -> {
          action.run(connection);
          return Boolean.TRUE;
        });
  }

  /** Runs the callback inside a transaction with app.tenant_id set for RLS. */
  private <T> T asTenant(UUID tenant, ConnectionCallback<T> callback) {
    return jdbc.execute(
        (ConnectionCallback<T>)
            connection -> {
              connection.setAutoCommit(false);
              try (PreparedStatement statement =
                  connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
                statement.setString(1, tenant.toString());
                statement.execute();
              }
              try {
                T result = callback.doInConnection(connection);
                connection.commit();
                return result;
              } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
              } finally {
                connection.setAutoCommit(true);
              }
            });
  }

  @FunctionalInterface
  private interface TenantAction {
    void run(Connection connection) throws SQLException;
  }

  /** Starts PostgreSQL 16 with the same roles as the local environment. */
  static final class PostgresInitializer
      implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("classroom")
            .withCopyFileToContainer(
                MountableFile.forHostPath(
                    Path.of("../../infra/local/classroom-postgres/01-roles.sql")),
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
}
