package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.application.PersonaResumen;
import java.util.UUID;

public interface ActualizarPersonaUseCase {
  PersonaResumen actualizar(UUID personaId, byte[] datosCifrados);
}
