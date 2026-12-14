package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.domain.Unidad;

/** The unit returned by a publication and whether the request created it. */
public record ResultadoUnidad(Unidad unidad, boolean creada) {

  public ResultadoUnidad {
    if (unidad == null) {
      throw new IllegalArgumentException("A result requires its unit");
    }
  }
}
