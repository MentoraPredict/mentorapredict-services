package ec.edu.mentora.peo;

import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Counts a person's student profiles under the given database tenant. */
final class ConsultaPerfilesPrueba {
  private final JdbcTemplate jdbc;
  private final TransactionTemplate transaccion;

  ConsultaPerfilesPrueba(JdbcTemplate jdbc, TransactionTemplate transaccion) {
    this.jdbc = jdbc;
    this.transaccion = transaccion;
  }

  Integer contar(UUID tenant, UUID persona) {
    return transaccion.execute(
        estado -> {
          jdbc.queryForObject(
              "select set_config('app.tenant_id', ?, true)", String.class, tenant.toString());
          return Objects.requireNonNull(
              jdbc.queryForObject(
                  "select count(*) from perfil_estudiante where persona_id = ?",
                  Integer.class,
                  persona));
        });
  }
}
