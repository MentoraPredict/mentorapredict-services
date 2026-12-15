package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;

public interface PerfilesRepositoryPort {
  void guardar(PerfilEstudiante perfil);

  void guardar(PerfilDocente perfil);

  void guardar(PerfilRepresentante perfil);
}
