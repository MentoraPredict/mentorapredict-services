package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.in.PerfilesUseCase;
import ec.edu.mentora.peo.interfaces.rest.api.PerfilesApi;
import ec.edu.mentora.peo.interfaces.rest.model.PerfilConCodigo;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PerfilesController implements PerfilesApi {
  private final PerfilesUseCase perfiles;

  public PerfilesController(PerfilesUseCase perfiles) {
    this.perfiles = perfiles;
  }

  @Override
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen registrarPerfilEstudiante(
      UUID personaId, PerfilConCodigo body) {
    return PersonaRestMapper.respuesta(
        perfiles.estudiante(personaId, body.getCodigoInstitucional()));
  }

  @Override
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen registrarPerfilDocente(
      UUID personaId, PerfilConCodigo body) {
    return PersonaRestMapper.respuesta(perfiles.docente(personaId, body.getCodigoInstitucional()));
  }

  @Override
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen registrarPerfilRepresentante(
      UUID personaId) {
    return PersonaRestMapper.respuesta(perfiles.representante(personaId));
  }
}
