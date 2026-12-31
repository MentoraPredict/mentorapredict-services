package ec.edu.mentora.assignment.application.port.out;

import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Tarea;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Output port of the {@code asg.tarea} aggregate and its optional rubric. */
public interface TareaRepository {

  /** Inserts a new assignment with its optional rubric. */
  void crear(Tarea tarea);

  /**
   * Updates the assignment when the stored version still equals {@code versionEsperada}.
   *
   * @param reemplazarRubrica true when the rubric changed and the stored one must be replaced
   * @return true when the row was updated, false when another writer changed the version first
   */
  boolean actualizar(Tarea tarea, long versionEsperada, boolean reemplazarRubrica);

  Optional<Tarea> buscar(UUID tareaId);

  /** Loads the assignment taking a row lock for the current transaction. */
  Optional<Tarea> buscarParaActualizar(UUID tareaId);

  List<Tarea> listar(UUID aulaId, @Nullable UUID unidadId, @Nullable EstadoTarea estado);
}
