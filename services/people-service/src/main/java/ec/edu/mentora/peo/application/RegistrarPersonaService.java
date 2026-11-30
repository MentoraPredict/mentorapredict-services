package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.platform.id.IdGenerator;
import java.util.Set;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPersonaService implements RegistrarPersonaUseCase {
  private final PersonaCommandsPort personas;
  private final IdGenerator ids;
  private final PublicadorEventosPeo eventos;

  public RegistrarPersonaService(
      PersonaCommandsPort personas, IdGenerator ids, PublicadorEventosPeo eventos) {
    this.personas = personas;
    this.ids = ids;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public PersonaResumen crear(byte[] datosCifrados) {
    UUID id = ids.newId();
    personas.crear(
        new Persona(id, new DatosPersonalesCifrados(datosCifrados), EstadoPersona.ACTIVA));
    eventos.personaRegistrada(id, EstadoPersona.ACTIVA.name());
    return new PersonaResumen(id, EstadoPersona.ACTIVA, Set.of());
  }
}
