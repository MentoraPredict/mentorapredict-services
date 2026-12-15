package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The migrations apply on an empty database and leave a safe schema (DOC-ARQ-06 section 11). */
@PruebaDeIntegracion
class MigracionesIT {

  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void lasMigracionesSeAplicanAlArrancarSobreUnaBaseVacia() {
    assertThat(flyway.info().applied())
        .extracting(migracion -> migracion.getVersion().getVersion())
        .containsExactly("1", "2", "3", "4", "5", "6");
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(
            jdbc.queryForObject(
                "select column_default from information_schema.columns "
                    + "where table_schema = 'public' and table_name = 'paralelo_grupo' "
                    + "and column_name = 'version'",
                String.class))
        .contains("0");
    assertThat(flyway.migrate().migrationsExecuted).isZero();
  }

  @Test
  void todaTablaTieneTenantIdConRlsForzadaYPolitica() {
    // Any table without protection is listed; only the history table of Flyway is allowed.
    assertThat(
            jdbc.queryForList(
                """
                select c.relname from pg_class c
                where c.relnamespace = 'public'::regnamespace and c.relkind in ('r', 'p')
                  and c.relname <> 'flyway_schema_history'
                  and not (
                    c.relrowsecurity and c.relforcerowsecurity
                    and exists (select 1 from pg_policy p where p.polrelid = c.oid)
                    and exists (
                      select 1 from pg_index i
                      join pg_attribute a
                        on a.attrelid = c.oid and a.attnum = any(i.indkey)
                      where i.indrelid = c.oid and i.indisprimary and a.attname = 'tenant_id'))
                """,
                String.class))
        .isEmpty();
  }

  @Test
  void elServicioUsaUnRolQueNoPuedeSaltarseRlsNiEsPropietario() {
    assertThat(jdbc.queryForObject("select current_user", String.class)).isEqualTo("aca_app");
    assertThat(
            jdbc.queryForObject(
                "select rolsuper or rolbypassrls or rolcreatedb or rolcreaterole "
                    + "from pg_roles where rolname = current_user",
                Boolean.class))
        .isFalse();
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_tables where tableowner = current_user", Integer.class))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "select has_schema_privilege(current_user, 'public', 'CREATE')", Boolean.class))
        .isFalse();
  }

  @Test
  void rolAplicacionTienePermisosDeTablasPeroNoDdlNiHistorial() {
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_roles where rolname = 'svc_app'", Integer.class))
        .isZero();
    for (String tabla :
        new String[] {"periodo_academico", "nivel_educativo", "grado_curso", "paralelo_grupo"}) {
      for (String permiso : new String[] {"SELECT", "INSERT", "UPDATE", "DELETE"}) {
        assertThat(
                jdbc.queryForObject(
                    "select has_table_privilege(current_user, ?, ?)",
                    Boolean.class,
                    tabla,
                    permiso))
            .as("%s en %s", permiso, tabla)
            .isTrue(); // DELETE comes from the unchanged fresh V1, not V3.
      }
    }
    assertThatThrownBy(() -> jdbc.execute("create table aca_ddl_prohibido (id integer)"))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() -> jdbc.queryForList("select * from flyway_schema_history"))
        .isInstanceOf(DataAccessException.class);
  }

  @Test
  void rechazaRaizHistoricaEnBaseCreadaConFresh() {
    Flyway incorrecta =
        Flyway.configure()
            .dataSource(flyway.getConfiguration().getDataSource())
            .locations("classpath:db/migration", "classpath:db/aca-common")
            .load();
    assertThatThrownBy(incorrecta::validate)
        .isInstanceOf(org.flywaydb.core.api.FlywayException.class)
        .hasMessageContaining("checksum mismatch");
  }
}
