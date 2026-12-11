package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.domain.Unidad;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Output port for the units of a classroom. */
public interface UnidadRepository {

  /** Inserts the unit of the current tenant. */
  void save(Unidad unidad);

  /** Finds a unit of the classroom, or empty when it belongs to another one. */
  Optional<Unidad> find(UUID aulaId, UUID unidadId);

  /** Units of the classroom ordered by their position. */
  List<Unidad> listar(UUID aulaId);

  /** Next free position inside the classroom. */
  int siguienteOrden(UUID aulaId);
}
