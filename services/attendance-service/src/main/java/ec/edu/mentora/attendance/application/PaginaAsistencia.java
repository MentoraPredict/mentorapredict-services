package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.domain.RegistroAsistencia;
import java.util.List;

/** One page of attendance records and the opaque cursor of the next page. */
public record PaginaAsistencia(List<RegistroAsistencia> registros, String siguientePagina) {

  public PaginaAsistencia {
    registros = List.copyOf(registros);
  }
}
