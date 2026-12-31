package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.ProyeccionRepository;
import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** In-memory AUL projections repository. */
final class ProyeccionesEnMemoria implements ProyeccionRepository {

  private final Map<UUID, UnidadProyectada> unidades = new LinkedHashMap<>();
  private final Map<UUID, AulaProyectada> aulas = new LinkedHashMap<>();

  @Override
  public Optional<UnidadProyectada> buscarUnidad(UUID unidadId) {
    return Optional.ofNullable(unidades.get(unidadId));
  }

  @Override
  public void guardarUnidad(UnidadProyectada unidad) {
    unidades.put(unidad.unidadId(), unidad);
  }

  @Override
  public Optional<AulaProyectada> buscarAula(UUID aulaId) {
    return Optional.ofNullable(aulas.get(aulaId));
  }

  @Override
  public void guardarAula(AulaProyectada aula) {
    aulas.put(aula.aulaId(), aula);
  }

  @Override
  public void marcarAulaCerrada(UUID aulaId, Instant cerradaEn) {
    AulaProyectada actual = aulas.get(aulaId);
    if (actual != null) {
      aulas.put(
          aulaId,
          new AulaProyectada(actual.aulaId(), actual.docenteId(), actual.nombre(), "ARCHIVADA"));
    }
  }

  void aulaConTitular(UUID aulaId, UUID docenteId) {
    guardarAula(new AulaProyectada(aulaId, docenteId, "Aula", "ACTIVA"));
  }

  void unidadEnAula(UUID unidadId, UUID aulaId, Instant publicadaEn) {
    guardarUnidad(new UnidadProyectada(unidadId, aulaId, "Unidad", 1, publicadaEn));
  }
}
