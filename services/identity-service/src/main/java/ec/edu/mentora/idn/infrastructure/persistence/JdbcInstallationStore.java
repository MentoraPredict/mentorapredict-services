package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.installation.InstallationStorePort;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

/** The identifier of the installation in PostgreSQL, readable before any institution is set. */
@Component
final class JdbcInstallationStore implements InstallationStorePort {
  private final InstitutionJdbc db;

  JdbcInstallationStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public UUID institutionId() {
    try {
      @Nullable UUID institution =
          db.jdbc().queryForObject("select institution_id from idn.installation", UUID.class);
      if (institution == null) {
        throw unavailable();
      }
      return institution;
    } catch (DataAccessException failure) {
      throw unavailable();
    }
  }

  private static ServiceUnavailableException unavailable() {
    return new ServiceUnavailableException("The installation identifier cannot be read");
  }
}
