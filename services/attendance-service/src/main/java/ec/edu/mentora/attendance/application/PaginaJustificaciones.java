package ec.edu.mentora.attendance.application;

import java.util.List;

/** One page of justifications and the opaque cursor of the next page. */
public record PaginaJustificaciones(List<JustificacionListada> justificaciones, String siguiente) {
  public PaginaJustificaciones {
    justificaciones = List.copyOf(justificaciones);
  }
}
