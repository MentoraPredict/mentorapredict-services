package ec.edu.mentora.peo.interfaces;

import ec.edu.mentora.peo.application.PaginaPersonas;

final class PaginaPersonasRestMapper {
  static ec.edu.mentora.peo.interfaces.rest.model.PaginaPersonas respuesta(PaginaPersonas pagina) {
    return new ec.edu.mentora.peo.interfaces.rest.model.PaginaPersonas(
        pagina.elementos().stream().map(PersonaRestMapper::respuesta).toList(),
        pagina.pagina(),
        pagina.tamano(),
        pagina.totalElementos(),
        pagina.totalPaginas());
  }

  private PaginaPersonasRestMapper() {}
}
