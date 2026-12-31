package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.TareaRepository;
import ec.edu.mentora.assignment.domain.EstadoTarea;
import ec.edu.mentora.assignment.domain.Tarea;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** In-memory assignment repository with the same optimistic-lock contract as the adapter. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class TareaEnMemoria implements TareaRepository {

  final Map<UUID, Tarea> guardadas = new LinkedHashMap<>();
  boolean fallarSiguienteActualizacion;

  @Override
  public void crear(Tarea tarea) {
    guardadas.put(tarea.id(), tarea);
  }

  @Override
  public boolean actualizar(Tarea tarea, long versionEsperada, boolean reemplazarRubrica) {
    if (fallarSiguienteActualizacion) {
      fallarSiguienteActualizacion = false;
      return false;
    }
    Tarea actual = guardadas.get(tarea.id());
    if (actual == null || actual.version() != versionEsperada) {
      return false;
    }
    guardadas.put(tarea.id(), tarea);
    return true;
  }

  @Override
  public Optional<Tarea> buscar(UUID tareaId) {
    return Optional.ofNullable(guardadas.get(tareaId));
  }

  @Override
  public Optional<Tarea> buscarParaActualizar(UUID tareaId) {
    return buscar(tareaId);
  }

  @Override
  public List<Tarea> listar(UUID aulaId, @Nullable UUID unidadId, @Nullable EstadoTarea estado) {
    return guardadas.values().stream()
        .filter(tarea -> tarea.aulaId().equals(aulaId))
        .filter(tarea -> unidadId == null || unidadId.equals(tarea.unidadId()))
        .filter(tarea -> estado == null || tarea.estado() == estado)
        .toList();
  }
}
