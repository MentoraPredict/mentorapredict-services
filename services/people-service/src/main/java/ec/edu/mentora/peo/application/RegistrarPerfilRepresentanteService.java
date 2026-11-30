package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.RegistrarPerfilRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class RegistrarPerfilRepresentanteService
    implements RegistrarPerfilRepresentanteUseCase {
  private final PersonaQueriesPort personas;
  private final PerfilesRepositoryPort perfiles;

  public RegistrarPerfilRepresentanteService(
      PersonaQueriesPort personas, PerfilesRepositoryPort perfiles) {
    this.personas = personas;
    this.perfiles = perfiles;
  }

  @Override
  public void registrar(UUID personaId) {
    var persona =
        personas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    perfiles.guardar(new PerfilRepresentante(persona.id(), EstadoPerfil.ACTIVO));
  }
}
