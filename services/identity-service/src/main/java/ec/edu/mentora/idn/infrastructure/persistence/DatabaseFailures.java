package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.function.Supplier;
import org.springframework.core.NestedRuntimeException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.InvalidDataAccessResourceUsageException;

/** Tells a database that cannot answer from a statement or a use of it that is wrong. */
final class DatabaseFailures {
  private DatabaseFailures() {}

  static <T> T reporting(Supplier<T> work) {
    try {
      return work.get();
    } catch (InvalidDataAccessResourceUsageException | InvalidDataAccessApiUsageException bug) {
      // A statement the database cannot run, or a wrong use of it, does not fix itself.
      throw bug;
    } catch (NestedRuntimeException failure) {
      throw unavailable();
    }
  }

  static ServiceUnavailableException unavailable() {
    return new ServiceUnavailableException("Institution storage is unavailable");
  }
}
