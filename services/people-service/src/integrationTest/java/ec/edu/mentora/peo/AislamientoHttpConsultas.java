package ec.edu.mentora.peo;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Reads test state, including all outbox rows rather than a limited pending batch. */
final class AislamientoHttpConsultas {
  private final JdbcTemplate jdbc;
  private final JdbcTemplate migrador;
  private final TransactionTemplate transaccion;

  AislamientoHttpConsultas(JdbcTemplate jdbc, Flyway flyway, TransactionTemplate transaccion) {
    this.jdbc = jdbc;
    this.migrador =
        new JdbcTemplate(Objects.requireNonNull(flyway.getConfiguration().getDataSource()));
    this.transaccion = transaccion;
  }

  int eventos(UUID tenant) {
    return Objects.requireNonNull(
        migrador.queryForObject(
            "select count(*) from outbox_evento where tenant_id = ?", Integer.class, tenant));
  }

  List<String> perfil(UUID tenant, UUID persona, String sql) {
    return Objects.requireNonNull(
        transaccion.execute(
            estado -> {
              jdbc.queryForObject(
                  "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
              return jdbc.queryForList(sql, String.class, persona);
            }));
  }
}
