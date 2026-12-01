package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilRepresentanteUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilRepresentanteService implements RegistrarPerfilRepresentanteUseCase {
  private final PersonaQueriesPort personas;
  private final PerfilesRepositoryPort perfiles;
  private final PublicadorEventosPeo eventos;

  public RegistrarPerfilRepresentanteService(
      PersonaQueriesPort personas, PerfilesRepositoryPort perfiles, PublicadorEventosPeo eventos) {
    this.personas = personas;
    this.perfiles = perfiles;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public void registrar(UUID personaId) {
    var persona =
        personas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    PerfilRepresentante perfil = PerfilRepresentante.registrar(persona.id());
    perfiles.guardar(perfil);
    eventos.perfilRepresentanteRegistrado(persona.id(), perfil.estado().name());
  }
}
