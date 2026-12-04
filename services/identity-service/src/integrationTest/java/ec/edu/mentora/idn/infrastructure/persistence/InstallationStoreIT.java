package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The identifier of the installation, created by the migrations and read by the application. */
class InstallationStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void theIdentifierIsCreatedOnceAndDoesNotChangeOnARestart() {
    UUID first = read();

    DATABASE.migrateTo("latest");

    assertThat(read()).isEqualTo(first);
    assertThat(jdbc().queryForObject("select count(*) from idn.installation", Long.class))
        .isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "update idn.installation set institution_id = gen_random_uuid()",
        "insert into idn.installation (singleton) values (true)",
        "delete from idn.installation"
      })
  void theApplicationCannotChangeIt(String statement) {
    assertThatThrownBy(() -> jdbc().update(statement))
        .isInstanceOf(DataAccessException.class)
        .rootCause()
        .hasMessageContaining("permission denied");
  }

  private static UUID read() {
    return new JdbcInstallationStore(Objects.requireNonNull(jdbc().getDataSource()))
        .institutionId();
  }

  private static JdbcTemplate jdbc() {
    return DATABASE.jdbc().jdbc();
  }
}
