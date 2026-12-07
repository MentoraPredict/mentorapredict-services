package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import java.util.UUID;
import javax.sql.DataSource;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** The identifier of the installation in PostgreSQL, readable before any institution is set. */
final class JdbcInstallationStore implements InstallationStorePort {
  private final JdbcTemplate jdbc;

  JdbcInstallationStore(DataSource dataSource) {
    this.jdbc = new JdbcTemplate(dataSource);
  }

  @Override
  public UUID institutionId() {
    try {
      @Nullable UUID institution =
          jdbc.queryForObject("select institution_id from idn.installation", UUID.class);
      if (institution == null) {
        throw unavailable();
      }
      return institution;
    } catch (DataAccessException failure) {
      throw unavailable();
    }
  }

  private static IllegalStateException unavailable() {
    return new IllegalStateException("The installation identifier cannot be read");
  }
}
