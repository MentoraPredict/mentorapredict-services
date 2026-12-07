package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.ActualizarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActualizarPersonaService implements ActualizarPersonaUseCase {
  private final PersonaCommandsPort comandos;
  private final PersonaQueriesPort consultas;
  private final PublicadorEventosPeo eventos;

  public ActualizarPersonaService(
      PersonaCommandsPort comandos, PersonaQueriesPort consultas, PublicadorEventosPeo eventos) {
    this.comandos = comandos;
    this.consultas = consultas;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public PersonaResumen actualizar(UUID personaId, byte[] datosCifrados) {
    PersonaResumen actual =
        consultas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    if (!comandos.actualizarDatos(personaId, new DatosPersonalesCifrados(datosCifrados))) {
      throw new PersonaNoEncontradaException(personaId);
    }
    eventos.datosPersonalesActualizados(personaId, actual.estado().name());
    return actual;
  }
}
