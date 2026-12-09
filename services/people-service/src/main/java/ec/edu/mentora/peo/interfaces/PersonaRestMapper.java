package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.FiltroPersonas;
import ec.edu.mentora.peo.application.PersonaResumen;
import ec.edu.mentora.peo.domain.EstadoPersona;
import ec.edu.mentora.peo.domain.RolInstitucional;
import ec.edu.mentora.peo.interfaces.rest.model.PersonasFiltro;
import java.util.List;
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

  static FiltroPersonas filtro(@Nullable PersonasFiltro filtro) {
    return new FiltroPersonas(
        filtro == null ? null : filtro.getId(),
        filtro == null || filtro.getRol() == null
            ? null
            : RolInstitucional.valueOf(filtro.getRol().name()),
        filtro == null || filtro.getEstado() == null
            ? null
            : EstadoPersona.valueOf(filtro.getEstado().name()),
        filtro == null || filtro.getPagina() == null ? 0 : filtro.getPagina(),
        filtro == null || filtro.getTamano() == null ? 20 : filtro.getTamano());
  }

  private PersonaRestMapper() {}
}
