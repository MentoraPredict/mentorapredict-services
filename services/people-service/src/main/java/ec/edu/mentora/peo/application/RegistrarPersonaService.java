package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import ec.edu.mentora.peo.application.port.out.PersonaRepositoryPort;
import ec.edu.mentora.peo.domain.DatosPersonalesCifrados;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.platform.id.IdGenerator;
import java.util.UUID;

public final class RegistrarPersonaService implements RegistrarPersonaUseCase {
  private final PersonaRepositoryPort personas;
  private final IdGenerator ids;

  public RegistrarPersonaService(PersonaRepositoryPort personas, IdGenerator ids) {
    this.personas = personas;
    this.ids = ids;
  }

  @Override
  public UUID registrar(DatosPersonalesCifrados datos) {
    UUID id = ids.newId();
    personas.guardar(new Persona(id, datos, EstadoPersona.ACTIVA));
    return id;
  }
}
