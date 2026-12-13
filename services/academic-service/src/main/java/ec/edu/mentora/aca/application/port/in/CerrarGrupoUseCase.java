package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.UUID;

public interface CerrarGrupoUseCase {
  ParaleloGrupo ejecutar(UUID id, long versionEsperada);
}
