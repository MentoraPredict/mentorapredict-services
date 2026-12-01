package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.evento.PublicadorEventosPeo;
import ec.edu.mentora.peo.application.port.out.PerfilesRepositoryPort;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import org.springframework.stereotype.Service;

/**
 * Persists each institutional profile and records its matching event in the caller's transaction.
 */
@Service
public class RegistroPerfiles {
  private final PerfilesRepositoryPort perfiles;
  private final PublicadorEventosPeo eventos;

  public RegistroPerfiles(PerfilesRepositoryPort perfiles, PublicadorEventosPeo eventos) {
    this.perfiles = perfiles;
    this.eventos = eventos;
  }

  public void registrar(PerfilDocente perfil) {
    perfiles.guardar(perfil);
    eventos.perfilDocenteRegistrado(perfil.personaId(), perfil.estado().name());
  }

  public void registrar(PerfilEstudiante perfil) {
    perfiles.guardar(perfil);
    eventos.perfilEstudianteRegistrado(perfil.personaId(), perfil.estado().name());
  }

  public void registrar(PerfilRepresentante perfil) {
    perfiles.guardar(perfil);
    eventos.perfilRepresentanteRegistrado(perfil.personaId(), perfil.estado().name());
  }
}
