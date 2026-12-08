package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.application.PersonaResumen;
import java.util.UUID;

public interface PerfilesUseCase {
  PersonaResumen estudiante(UUID personaId, String codigoInstitucional);

  PersonaResumen docente(UUID personaId, String codigoInstitucional);

  PersonaResumen representante(UUID personaId);
}
