package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ActualizarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class ActualizarPersonaService implements ActualizarPersonaUseCase {
  private final PersonaCommandsPort comandos;
  private final PersonaQueriesPort consultas;

  public ActualizarPersonaService(PersonaCommandsPort comandos, PersonaQueriesPort consultas) {
    this.comandos = comandos;
    this.consultas = consultas;
  }

  @Override
  public PersonaResumen actualizar(UUID personaId, byte[] datosCifrados) {
    PersonaResumen actual =
        consultas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    if (!comandos.actualizarDatos(personaId, new DatosPersonalesCifrados(datosCifrados))) {
      throw new PersonaNoEncontradaException(personaId);
    }
    return actual;
  }
}
