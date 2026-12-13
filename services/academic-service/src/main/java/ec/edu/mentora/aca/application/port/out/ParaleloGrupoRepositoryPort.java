package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for groups/parallels. */
public interface ParaleloGrupoRepositoryPort {
  void guardar(ParaleloGrupo grupo);

  Optional<ParaleloGrupo> buscar(UUID id);

  List<ParaleloGrupo> listarPorPeriodo(UUID periodoId);

  List<ParaleloGrupo> listar();

  boolean existeOperativoEnPeriodoVigente(UUID cursoId);

  int actualizarCupo(UUID id, int capacidad, long versionEsperada);
}
