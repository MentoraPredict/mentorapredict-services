package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaCommandsPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.platform.id.IdGenerator;
import java.util.Set;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class RegistrarPersonaService implements RegistrarPersonaUseCase {
  private final PersonaCommandsPort personas;
  private final IdGenerator ids;

  public RegistrarPersonaService(PersonaCommandsPort personas, IdGenerator ids) {
    this.personas = personas;
    this.ids = ids;
  }

  @Override
  public PersonaResumen crear(byte[] datosCifrados) {
    UUID id = ids.newId();
    personas.crear(
        new Persona(id, new DatosPersonalesCifrados(datosCifrados), EstadoPersona.ACTIVA));
    return new PersonaResumen(id, EstadoPersona.ACTIVA, Set.of());
  }
}
