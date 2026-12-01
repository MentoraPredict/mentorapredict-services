package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.Aula;
import java.util.Optional;
import java.util.UUID;

/** Output port for the persistence of classrooms. */
public interface AulaRepository {

  /** Inserts the classroom of the current tenant. */
  void save(Aula aula);

  /** Finds the classroom of the current tenant, or empty when it belongs to another institution. */
  Optional<Aula> findById(UUID id);
}
