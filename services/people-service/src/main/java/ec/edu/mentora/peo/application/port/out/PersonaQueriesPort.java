package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PaginaPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import java.util.Optional;
import java.util.UUID;

public interface PersonaQueriesPort {
  Optional<PersonaResumen> buscar(UUID personaId);

  PaginaPersonas listar(FiltroPersonas filtro);
}
