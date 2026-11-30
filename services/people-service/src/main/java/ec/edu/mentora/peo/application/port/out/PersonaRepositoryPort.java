package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.domain.Persona;
import ec.edu.mentora.peo.domain.PerfilDocente;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.Optional;
import java.util.UUID;

public interface PersonaRepositoryPort {
  void guardar(Persona persona);
  Optional<Persona> buscar(UUID personaId);
  void guardarPerfil(PerfilEstudiante perfil);
  void guardarPerfil(PerfilDocente perfil);
  void guardarPerfil(PerfilRepresentante perfil);
  void guardarVinculo(VinculoEstudianteRepresentante vinculo);
}
