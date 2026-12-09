package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.ParaleloGrupo;

public interface CrearGrupoUseCase {
  ParaleloGrupo crear(CrearGrupoCommand command);
}
