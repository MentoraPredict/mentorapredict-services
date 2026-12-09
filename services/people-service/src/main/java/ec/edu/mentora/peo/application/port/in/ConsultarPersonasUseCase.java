package ec.edu.mentora.peo.application.port.in;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import java.util.UUID;

public interface ConsultarPersonasUseCase {
  PersonaResumen consultar(UUID personaId);

  PaginaPersonas listar(FiltroPersonas filtro);
}
