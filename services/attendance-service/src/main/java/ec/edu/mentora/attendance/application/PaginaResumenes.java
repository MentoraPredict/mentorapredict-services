package ec.edu.mentora.attendance.application;

import java.util.List;

/** One page of attendance summaries and the opaque cursor of the next page. */
public record PaginaResumenes(List<ResumenAsistencia> resumenes, String siguiente) {
  public PaginaResumenes {
    resumenes = List.copyOf(resumenes);
  }
}
