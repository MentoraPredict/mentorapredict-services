package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilDocenteUseCase;
import ec.edu.mentora.peo.domain.PerfilDocente;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilDocenteService implements RegistrarPerfilDocenteUseCase {
  private final ConsultarPersonasUseCase personas;
  private final RegistroPerfiles perfiles;

  public RegistrarPerfilDocenteService(
      ConsultarPersonasUseCase personas, RegistroPerfiles perfiles) {
    this.personas = personas;
    this.perfiles = perfiles;
  }

  @Override
  @Transactional
  public void registrar(UUID personaId, String codigoInstitucional) {
    var persona = personas.consultar(personaId);
    PerfilDocente perfil = PerfilDocente.registrar(persona.id(), codigoInstitucional);
    perfiles.registrar(perfil);
  }
}
