package ec.edu.mentora.aca.application.port.in;

import ec.edu.mentora.aca.domain.ParaleloGrupo;
import java.util.UUID;

public interface AbrirGrupoUseCase {
  ParaleloGrupo ejecutar(UUID id, long versionEsperada);
}
