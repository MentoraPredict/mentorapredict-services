package ec.edu.mentora.aca.domain;

import java.util.Objects;

/** Institutional course data grouped for domain creation and updates. */
public record DatosGradoCurso(
    CodigoInstitucional codigo, String nombre, int orden, EstadoCurso estado) {
  public DatosGradoCurso {
    Objects.requireNonNull(codigo, "Grade/course code is required");
    Objects.requireNonNull(nombre, "Grade/course name is required");
    Objects.requireNonNull(estado, "Grade/course state is required");
  }
}
