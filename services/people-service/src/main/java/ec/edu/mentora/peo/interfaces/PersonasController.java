package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.port.in.PersonasUseCase;
import ec.edu.mentora.peo.interfaces.rest.api.PersonasApi;
import ec.edu.mentora.peo.interfaces.rest.model.DatosCifrados;
import ec.edu.mentora.peo.interfaces.rest.model.PersonasFiltro;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PersonasController implements PersonasApi {
  private static final String ROLES_GESTION_PERSONAS = "hasAnyRole('ADM', 'AUT', 'SEC')";
  private final PersonasUseCase personas;
  private final HttpServletRequest request;

  public PersonasController(PersonasUseCase personas, HttpServletRequest request) {
    this.personas = personas;
    this.request = request;
  }

  @Override
  @PreAuthorize(ROLES_GESTION_PERSONAS)
  public ec.edu.mentora.peo.interfaces.rest.model.PaginaPersonas listarPersonas(
      @Nullable PersonasFiltro filtro) {
    return PaginaPersonasRestMapper.respuesta(
        personas.listar(PersonaRestMapper.filtro(filtro, request)));
  }

  @Override
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(ROLES_GESTION_PERSONAS)
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen crearPersona(DatosCifrados body) {
    return PersonaRestMapper.respuesta(personas.crear(body.getDatosCifrados()));
  }

  @Override
  @PreAuthorize(ROLES_GESTION_PERSONAS)
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen obtenerPersona(UUID personaId) {
    return PersonaRestMapper.respuesta(personas.consultar(personaId));
  }

  @Override
  @PreAuthorize(ROLES_GESTION_PERSONAS)
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen actualizarDatosPersonales(
      UUID personaId, DatosCifrados body) {
    return PersonaRestMapper.respuesta(personas.actualizar(personaId, body.getDatosCifrados()));
  }
}
