package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Upgrade of a historical Flyway history in an isolated PostgreSQL instance. */
class MigracionHistoricaIT {
  private static final String HISTORICA = "classpath:db/migration";
  private static final String NUEVA = "classpath:db/aca-fresh";
  private static final String COMUN = "classpath:db/aca-common";

  @Test
  void preservaHistorialYDatosTrasTransferenciaDePropiedadPorDba() {
    try (PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:17-alpine")
            .withCopyFileToContainer(
                MountableFile.forClasspathResource("aca-roles.sql"),
                "/docker-entrypoint-initdb.d/01-roles.sql")) {
      postgres.start();
      JdbcTemplate admin = conexion(postgres, postgres.getUsername(), postgres.getPassword());
      prepararHistorial(postgres, admin);
      List<Map<String, Object>> historial = historial(admin);
      comprobarRutasIncorrectas(postgres, admin, historial);
      comprobarTransicion(postgres, admin, historial);
    }
  }

  private static void prepararHistorial(PostgreSQLContainer postgres, JdbcTemplate admin) {
    admin.execute(
        "create role svc_migrator login password 'legacy' nosuperuser nocreatedb nocreaterole"
            + " nobypassrls");
    admin.execute("create role svc_app nologin nosuperuser nocreatedb nocreaterole nobypassrls");
    admin.execute("grant usage, create on schema public to svc_migrator");
    Flyway anterior = flyway(postgres, "svc_migrator", "legacy", HISTORICA);
    assertThat(anterior.migrate().migrationsExecuted).isEqualTo(2);
    admin.execute(
        "insert into nivel_educativo (tenant_id, id, codigo, nombre, orden, estado) "
            + "values ('11111111-1111-1111-1111-111111111111', "
            + "'22222222-2222-2222-2222-222222222222', 'EGB', 'Nivel', 1, 'ACTIVO')");
    insertarPeriodoAnterior(admin);
  }

  private static void comprobarRutasIncorrectas(
      PostgreSQLContainer postgres, JdbcTemplate admin, List<Map<String, Object>> historial) {
    Flyway rutaIncorrecta = flyway(postgres, "svc_migrator", "legacy", NUEVA, COMUN);
    assertThatThrownBy(rutaIncorrecta::validate)
        .isInstanceOf(FlywayException.class)
        .hasMessageContaining("checksum mismatch");
    Flyway ambas = flyway(postgres, "svc_migrator", "legacy", HISTORICA, NUEVA, COMUN);
    assertThatThrownBy(ambas::validate)
        .isInstanceOf(FlywayException.class)
        .hasMessageContaining("more than one migration");
    assertThat(historial(admin)).isEqualTo(historial);
  }

  private static void comprobarTransicion(
      PostgreSQLContainer postgres, JdbcTemplate admin, List<Map<String, Object>> historial) {
    Flyway migrador = flyway(postgres, "aca_migrator", "aca_migrator", HISTORICA, COMUN);
    assertThatThrownBy(migrador::migrate).isInstanceOf(FlywayException.class);
    assertThat(historial(admin)).isEqualTo(historial);
    transferirPropiedad(admin);
    assertThat(migrador.migrate().migrationsExecuted).isEqualTo(4);
    assertThat(migrador.migrate().migrationsExecuted).isZero();
    assertThat(migrador.info().pending()).isEmpty();
    assertThat(historial(admin).subList(0, 2)).isEqualTo(historial);
    assertThat(admin.queryForObject("select nombre from nivel_educativo", String.class))
        .isEqualTo("Nivel");
    comprobarPeriodoAnterior(admin);
    assertThat(
            admin.queryForObject(
                "select count(*) from pg_class where oid in ('periodo_academico'::regclass,"
                    + " 'nivel_educativo'::regclass, 'grado_curso'::regclass,"
                    + " 'paralelo_grupo'::regclass, 'aca_outbox'::regclass) and relrowsecurity and"
                    + " relforcerowsecurity",
                Integer.class))
        .isEqualTo(5);
    comprobarPermisos(postgres, admin);
  }

  @Test
  void v4ConservaPeriodoExistenteEnRutaFresh() {
    try (PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:17-alpine")
            .withCopyFileToContainer(
                MountableFile.forClasspathResource("aca-roles.sql"),
                "/docker-entrypoint-initdb.d/01-roles.sql")) {
      postgres.start();
      JdbcTemplate admin = conexion(postgres, postgres.getUsername(), postgres.getPassword());
      Flyway previo =
          Flyway.configure()
              .dataSource(postgres.getJdbcUrl(), "aca_migrator", "aca_migrator")
              .locations(NUEVA, COMUN)
              .target("3")
              .load();
      assertThat(previo.migrate().migrationsExecuted).isEqualTo(3);
      insertarPeriodoAnterior(admin);
      List<Map<String, Object>> anterior = historial(admin);
      Flyway actual = flyway(postgres, "aca_migrator", "aca_migrator", NUEVA, COMUN);
      assertThat(actual.migrate().migrationsExecuted).isEqualTo(3);
      assertThat(historial(admin).subList(0, 3)).isEqualTo(anterior);
      comprobarPeriodoAnterior(admin);
      assertThat(actual.migrate().migrationsExecuted).isZero();
    }
  }

  private static void insertarPeriodoAnterior(JdbcTemplate jdbc) {
    jdbc.execute(
        "insert into periodo_academico (tenant_id,id,codigo,nombre,fecha_inicio,fecha_fin,estado)"
            + " values ('11111111-1111-1111-1111-111111111111',"
            + " '33333333-3333-3333-3333-333333333333', '2026', 'Historico', date '2026-01-01',"
            + " date '2026-12-31', 'PLANIFICADO')");
  }

  private static void comprobarPeriodoAnterior(JdbcTemplate jdbc) {
    assertThat(
            jdbc.queryForObject(
                "select version from periodo_academico where codigo='2026'", Long.class))
        .isEqualTo(0L);
    assertThat(
            jdbc.queryForObject(
                "select nombre from periodo_academico where codigo='2026'", String.class))
        .isEqualTo("Historico");
  }

  private static void transferirPropiedad(JdbcTemplate admin) {
    // Simulate a DBA transferring only ACA objects and Flyway history, not cluster roles.
    for (String tabla :
        new String[] {
          "periodo_academico",
          "nivel_educativo",
          "grado_curso",
          "paralelo_grupo",
          "flyway_schema_history"
        }) {
      admin.execute("alter table " + tabla + " owner to aca_migrator");
    }
  }

  private static void comprobarPermisos(PostgreSQLContainer postgres, JdbcTemplate admin) {
    JdbcTemplate app = conexion(postgres, "aca_app", "aca_app");
    for (String tabla :
        new String[] {"periodo_academico", "nivel_educativo", "grado_curso", "paralelo_grupo"}) {
      for (String permiso : new String[] {"SELECT", "INSERT", "UPDATE"}) {
        assertThat(
                app.queryForObject(
                    "select has_table_privilege(current_user, ?, ?)",
                    Boolean.class,
                    tabla,
                    permiso))
            .isTrue();
      }
    }
    assertThat(
            app.queryForObject(
                "select has_table_privilege(current_user, 'nivel_educativo', 'DELETE')",
                Boolean.class))
        .isFalse();
    assertThat(
            admin.queryForObject(
                "select has_table_privilege('svc_app', 'nivel_educativo', 'DELETE')",
                Boolean.class))
        .isTrue();
  }

  private static List<Map<String, Object>> historial(JdbcTemplate jdbc) {
    return jdbc.queryForList(
        "select installed_rank, version, checksum, success from flyway_schema_history order by"
            + " installed_rank");
  }

  private static JdbcTemplate conexion(PostgreSQLContainer postgres, String usuario, String clave) {
    return new JdbcTemplate(new DriverManagerDataSource(postgres.getJdbcUrl(), usuario, clave));
  }

  private static Flyway flyway(
      PostgreSQLContainer postgres, String usuario, String clave, String... ubicaciones) {
    return Flyway.configure()
        .dataSource(postgres.getJdbcUrl(), usuario, clave)
        .locations(ubicaciones)
        .load();
  }
}
