package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.RolInstitucional;
import ec.edu.mentora.peo.interfaces.rest.model.PersonasFiltro;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

final class PersonaRestMapper {
  static ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen respuesta(PersonaResumen persona) {
    List<ec.edu.mentora.peo.interfaces.rest.model.RolInstitucional> roles =
        persona.roles().stream()
            .map(ec.edu.mentora.peo.interfaces.rest.model.RolInstitucional::valueOf)
            .toList();
    return new ec.edu.mentora.peo.interfaces.rest.model.PersonaResumen(
        persona.id(),
        ec.edu.mentora.peo.interfaces.rest.model.EstadoPersona.valueOf(persona.estado().name()),
        roles);
  }

  static FiltroPersonas filtro(@Nullable PersonasFiltro filtro, HttpServletRequest request) {
    PersonasFiltro valores = filtro == null ? new PersonasFiltro() : filtro;
    aplicarParametros(valores, request);
    return new FiltroPersonas(
        valores.getId(),
        valores.getRol() == null ? null : RolInstitucional.valueOf(valores.getRol().name()),
        valores.getEstado() == null ? null : EstadoPersona.valueOf(valores.getEstado().name()),
        valores.getPagina() == null ? 0 : valores.getPagina(),
        valores.getTamano() == null ? 20 : valores.getTamano());
  }

  private static void aplicarParametros(PersonasFiltro valores, HttpServletRequest request) {
    String id = request.getParameter("filtro[id]");
    String rol = request.getParameter("filtro[rol]");
    String estado = request.getParameter("filtro[estado]");
    String pagina = request.getParameter("filtro[pagina]");
    String tamano = request.getParameter("filtro[tamano]");
    if (id != null) {
      valores.setId(UUID.fromString(id));
    }
    if (rol != null) {
      valores.setRol(ec.edu.mentora.peo.interfaces.rest.model.RolInstitucional.valueOf(rol));
    }
    if (estado != null) {
      valores.setEstado(ec.edu.mentora.peo.interfaces.rest.model.EstadoPersona.valueOf(estado));
    }
    if (pagina != null) {
      valores.setPagina(Integer.parseInt(pagina));
    }
    if (tamano != null) {
      valores.setTamano(Integer.parseInt(tamano));
    }
  }

  private PersonaRestMapper() {}
}
