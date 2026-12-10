package ec.edu.mentora.idn;

import static org.assertj.core.api.Assertions.assertThat;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Integration checks using PostgreSQL with separate local application and migration roles. */
@IdentityIntegrationTest
class IdentityPostgresIT {
  @Autowired private JdbcTemplate jdbc;
  @Autowired private Flyway flyway;

  @Test
  void migrationCreatesIdentitySchema() {
    assertThat(flyway.info().applied())
        .extracting(migration -> migration.getVersion().getVersion())
        .contains("1", "2");
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(jdbc.queryForObject("select to_regnamespace('idn') is not null", Boolean.class))
        .isTrue();
  }

  @Test
  void applicationRoleCannotCreateOrBypassRls() {
    assertThat(jdbc.queryForObject("select current_user", String.class)).isEqualTo("idn_app");
    assertThat(
            jdbc.queryForObject(
                "select rolsuper or rolbypassrls from pg_roles where rolname = current_user",
                Boolean.class))
        .isFalse();
    assertThat(
            jdbc.queryForObject(
                "select has_schema_privilege(current_user, 'idn', 'CREATE')", Boolean.class))
        .isFalse();
  }
}
