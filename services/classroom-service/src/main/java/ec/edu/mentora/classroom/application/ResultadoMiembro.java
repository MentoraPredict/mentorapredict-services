package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.domain.MiembroAula;

/** The member returned by an enrollment and whether this call changed its state. */
public record ResultadoMiembro(MiembroAula miembro, boolean creado) {

  public ResultadoMiembro {
    if (miembro == null) {
      throw new IllegalArgumentException("A result requires its member");
    }
  }
}
