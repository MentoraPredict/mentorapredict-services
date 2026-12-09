package ec.edu.mentora.peo.application;

import ec.edu.mentora.peo.application.port.in.ConsultarPersonasUseCase;
import ec.edu.mentora.peo.application.port.in.PerfilesUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilDocenteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilEstudianteUseCase;
import ec.edu.mentora.peo.application.port.in.RegistrarPerfilRepresentanteUseCase;
import java.util.UUID;

@org.springframework.stereotype.Service
public final class PerfilesService implements PerfilesUseCase {
  private final RegistrarPerfilEstudianteUseCase estudiante;
  private final RegistrarPerfilDocenteUseCase docente;
  private final RegistrarPerfilRepresentanteUseCase representante;
  private final ConsultarPersonasUseCase personas;

  public PerfilesService(
      RegistrarPerfilEstudianteUseCase estudiante,
      RegistrarPerfilDocenteUseCase docente,
      RegistrarPerfilRepresentanteUseCase representante,
      ConsultarPersonasUseCase personas) {
    this.estudiante = estudiante;
    this.docente = docente;
    this.representante = representante;
    this.personas = personas;
  }

  @Override
  public PersonaResumen estudiante(UUID personaId, String codigoInstitucional) {
    estudiante.registrar(personaId, codigoInstitucional);
    return personas.consultar(personaId);
  }

  @Override
  public PersonaResumen docente(UUID personaId, String codigoInstitucional) {
    docente.registrar(personaId, codigoInstitucional);
    return personas.consultar(personaId);
  }

  @Override
  public PersonaResumen representante(UUID personaId) {
    representante.registrar(personaId);
    return personas.consultar(personaId);
  }
}
