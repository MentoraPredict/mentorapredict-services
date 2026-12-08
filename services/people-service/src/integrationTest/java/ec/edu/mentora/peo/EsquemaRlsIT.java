package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

@PruebaDeIntegracion
class EsquemaRlsIT {
  @Autowired private Flyway flyway;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void flywayInstalaElEsquemaYPoliticasRls() {
    assertThat(flyway.info().applied()).hasSize(3);
    assertThat(flyway.info().pending()).isEmpty();
    assertThat(
            jdbc.queryForObject(
                "select relrowsecurity and relforcerowsecurity from pg_class where relname ="
                    + " 'outbox_evento'",
                Boolean.class))
        .isTrue();
  }

  @Test
  void rolAplicacionNoPuedeConsultarOutboxDirectamente() {
    assertThatThrownBy(() -> jdbc.queryForList("select payload from outbox_evento"))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(
            () -> jdbc.update("update outbox_evento set published_at = current_timestamp"))
        .isInstanceOf(DataAccessException.class);
  }
}
