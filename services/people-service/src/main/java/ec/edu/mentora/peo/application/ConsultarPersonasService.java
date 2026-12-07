package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class ConsultarPersonasService implements ConsultarPersonasUseCase {
  private final PersonaQueriesPort personas;

  public ConsultarPersonasService(PersonaQueriesPort personas) {
    this.personas = personas;
  }

  @Override
  public PersonaResumen consultar(UUID personaId) {
    return personas
        .buscar(personaId)
        .orElseThrow(() -> new PersonaNoEncontradaException(personaId));
  }

  @Override
  public PaginaPersonas listar(FiltroPersonas filtro) {
    return personas.listar(filtro);
  }
}
