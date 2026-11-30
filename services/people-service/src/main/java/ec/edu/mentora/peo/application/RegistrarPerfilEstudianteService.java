package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.application.port.out.PersonaQueriesPort;
import ec.edu.mentora.peo.domain.EstadoPerfil;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PersonaNoEncontradaException;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilEstudianteService implements RegistrarPerfilEstudianteUseCase {
  private final PersonaQueriesPort personas;
  private final PerfilesRepositoryPort perfiles;
  private final PublicadorEventosPeo eventos;

  public RegistrarPerfilEstudianteService(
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
    perfiles.guardar(new PerfilEstudiante(persona.id(), codigoInstitucional, EstadoPerfil.ACTIVO));
    eventos.perfilEstudianteRegistrado(persona.id(), EstadoPerfil.ACTIVO.name());
  }
}
