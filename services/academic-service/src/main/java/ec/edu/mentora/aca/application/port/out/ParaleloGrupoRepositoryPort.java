package ec.edu.mentora.aca.application.port.out;

import ec.edu.mentora.aca.domain.ParaleloGrupo;

/** Persistence port for groups/parallels. */
public interface ParaleloGrupoRepositoryPort {
  void guardar(ParaleloGrupo grupo);
}
