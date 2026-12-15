package ec.edu.mentora.aca;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.Objects;

/** Assertions shared by PostgreSQL concurrency tests. */
final class AsercionesConcurrencia {
  private AsercionesConcurrencia() {}

  static void verificarTimeout(Throwable error) {
    Throwable actual = error;
    while (actual != null && !(actual instanceof SQLException)) {
      actual = actual.getCause();
    }
    assertThat(actual).isInstanceOf(SQLException.class);
    assertThat(((SQLException) Objects.requireNonNull(actual)).getSQLState()).isEqualTo("55P03");
  }
}
