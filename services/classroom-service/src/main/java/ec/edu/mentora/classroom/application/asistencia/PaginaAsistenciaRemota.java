package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;

/** One page of attendance records and the opaque cursor of the next page. */
public record PaginaAsistenciaRemota(
    List<RegistroAsistenciaRemoto> registros, String siguientePagina) {

  public PaginaAsistenciaRemota {
    registros = List.copyOf(registros);
  }
}
