package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.domain.ActividadCalendario;

/** The calendar entry returned by a creation and whether the request created it. */
public record ResultadoCalendario(ActividadCalendario actividad, boolean creada) {

  public ResultadoCalendario {
    if (actividad == null) {
      throw new IllegalArgumentException("A result requires its calendar entry");
    }
  }
}
