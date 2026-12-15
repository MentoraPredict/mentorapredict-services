package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilRepresentanteUseCase;
import ec.edu.mentora.peo.domain.PerfilRepresentante;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

@org.springframework.stereotype.Service
public class RegistrarPerfilRepresentanteService implements RegistrarPerfilRepresentanteUseCase {
  private final ConsultarPersonasUseCase personas;
  private final RegistroPerfiles perfiles;

  public RegistrarPerfilRepresentanteService(
      ConsultarPersonasUseCase personas, RegistroPerfiles perfiles) {
    this.personas = personas;
    this.perfiles = perfiles;
  }

  @Override
  @Transactional
  public void registrar(UUID personaId) {
    var persona = personas.consultar(personaId);
    PerfilRepresentante perfil = PerfilRepresentante.registrar(persona.id());
    perfiles.registrar(perfil);
  }
}
