package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class RegistrarPerfilEstudianteService implements RegistrarPerfilEstudianteUseCase {
  private final PersonaQueriesPort personas;
  private final PerfilesRepositoryPort perfiles;

  public RegistrarPerfilEstudianteService(
      PersonaQueriesPort personas, PerfilesRepositoryPort perfiles) {
    this.personas = personas;
    this.perfiles = perfiles;
  }

  @Override
  public void registrar(UUID personaId, String codigoInstitucional) {
    var persona =
        personas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    perfiles.guardar(new PerfilEstudiante(persona.id(), codigoInstitucional, EstadoPerfil.ACTIVO));
  }
}
