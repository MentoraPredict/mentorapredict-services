package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.domain.PerfilEstudiante;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilEstudianteService implements RegistrarPerfilEstudianteUseCase {
  private final ConsultarPersonasUseCase personas;
  private final RegistroPerfiles perfiles;

  public RegistrarPerfilEstudianteService(
      ConsultarPersonasUseCase personas, RegistroPerfiles perfiles) {
    this.personas = personas;
    this.perfiles = perfiles;
  }

  @Override
  @Transactional
  public void registrar(UUID personaId, String codigoInstitucional) {
    var persona = personas.consultar(personaId);
    PerfilEstudiante perfil = PerfilEstudiante.registrar(persona.id(), codigoInstitucional);
    perfiles.registrar(perfil);
  }
}
