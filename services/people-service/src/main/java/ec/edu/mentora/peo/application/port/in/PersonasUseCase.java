package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import java.util.UUID;

public interface PersonasUseCase {
  PersonaResumen crear(byte[] datosCifrados);

  PersonaResumen consultar(UUID personaId);

  PersonaResumen actualizar(UUID personaId, byte[] datosCifrados);

  PaginaPersonas listar(FiltroPersonas filtro);
}
