package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ActualizarPersonaUseCase;
import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPersonaUseCase;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class PersonasService implements PersonasUseCase {
  private final RegistrarPersonaUseCase registrar;
  private final ConsultarPersonasUseCase consultar;
  private final ActualizarPersonaUseCase actualizar;

  public PersonasService(
      RegistrarPersonaUseCase registrar,
      ConsultarPersonasUseCase consultar,
      ActualizarPersonaUseCase actualizar) {
    this.registrar = registrar;
    this.consultar = consultar;
    this.actualizar = actualizar;
  }

  @Override
  public PersonaResumen crear(byte[] datosCifrados) {
    return registrar.crear(datosCifrados);
  }

  @Override
  public PersonaResumen consultar(UUID personaId) {
    return consultar.consultar(personaId);
  }

  @Override
  public PersonaResumen actualizar(UUID personaId, byte[] datosCifrados) {
    return actualizar.actualizar(personaId, datosCifrados);
  }

  @Override
  public PaginaPersonas listar(FiltroPersonas filtro) {
    return consultar.listar(filtro);
  }
}
