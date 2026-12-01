package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilDocenteUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilDocenteService implements RegistrarPerfilDocenteUseCase {
  private final PersonaQueriesPort personas;
  private final PerfilesRepositoryPort perfiles;
  private final PublicadorEventosPeo eventos;

  public RegistrarPerfilDocenteService(
      PersonaQueriesPort personas, PerfilesRepositoryPort perfiles, PublicadorEventosPeo eventos) {
    this.personas = personas;
    this.perfiles = perfiles;
    this.eventos = eventos;
  }

  @Override
  @Transactional
  public void registrar(UUID personaId, String codigoInstitucional) {
    var persona =
        personas.buscar(personaId).orElseThrow(() -> new PersonaNoEncontradaException(personaId));
    PerfilDocente perfil = PerfilDocente.registrar(persona.id(), codigoInstitucional);
    perfiles.guardar(perfil);
    eventos.perfilDocenteRegistrado(persona.id(), perfil.estado().name());
  }
}
