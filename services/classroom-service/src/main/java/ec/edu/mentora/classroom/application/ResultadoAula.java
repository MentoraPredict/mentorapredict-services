package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.domain.Aula;

/** The classroom returned by a creation, and whether the request created a new row. */
public record ResultadoAula(Aula aula, boolean creada) {

  public ResultadoAula {
    if (aula == null) {
      throw new IllegalArgumentException("A result requires its classroom");
    }
  }
}
