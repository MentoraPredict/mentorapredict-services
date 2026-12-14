package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.PersonasCifradoBackendService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/v2/personas")
@ConditionalOnProperty(name = "peo.crypto.api.enabled", havingValue = "true")
public class PersonasCifradoBackendController {
  private final PersonasCifradoBackendService personas;
  private final HttpServletRequest request;

  public PersonasCifradoBackendController(
      PersonasCifradoBackendService personas, HttpServletRequest request) {
    this.personas = personas;
    this.request = request;
  }

  public record Datos(@NotBlank @Size(max = 262144) String datosPersonales) {
    @Override
    public String toString() {
      return "Datos[redacted]";
    }
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen crear(
      @Valid @RequestBody Datos datos) {
    exigirTls();
    return PersonaRestMapper.respuesta(personas.crear(datos.datosPersonales()));
  }

  @PutMapping("/{personaId}")
  @PreAuthorize("hasAnyRole('ADM', 'AUT', 'SEC')")
  public ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen actualizar(
      @PathVariable UUID personaId, @Valid @RequestBody Datos datos) {
    exigirTls();
    return PersonaRestMapper.respuesta(personas.actualizar(personaId, datos.datosPersonales()));
  }

  private void exigirTls() {
    if (!request.isSecure()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Secure transport required");
    }
  }
}
