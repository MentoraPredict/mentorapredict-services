package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;

/** One page of justifications and the opaque cursor of the next page. */
public record PaginaJustificacionesRemota(
    List<JustificacionRemota> justificaciones, String siguientePagina) {

  public PaginaJustificacionesRemota {
    justificaciones = List.copyOf(justificaciones);
  }
}
