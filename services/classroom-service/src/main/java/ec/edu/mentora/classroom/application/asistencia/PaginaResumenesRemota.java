package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;

/** One page of attendance summaries and the opaque cursor of the next page. */
public record PaginaResumenesRemota(
    List<ResumenAsistenciaRemota> resumenes, String siguientePagina) {

  public PaginaResumenesRemota {
    resumenes = List.copyOf(resumenes);
  }
}
