package ec.edu.mentora.assignment.application.port.out;

import ec.edu.mentora.assignment.domain.AulaProyectada;
import ec.edu.mentora.assignment.domain.UnidadProyectada;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Output port of the local projections consumed from {@code mp.aul.unidad.v1} and {@code
 * mp.aul.aula.v1}.
 */
public interface ProyeccionRepository {

  Optional<UnidadProyectada> buscarUnidad(UUID unidadId);

  void guardarUnidad(UnidadProyectada unidad);

  Optional<AulaProyectada> buscarAula(UUID aulaId);

  void guardarAula(AulaProyectada aula);

  void marcarAulaCerrada(UUID aulaId, Instant cerradaEn);
}
