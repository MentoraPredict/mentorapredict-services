package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.domain.Anuncio;

/** The announcement returned by a publication and whether the request created it. */
public record ResultadoAnuncio(Anuncio anuncio, boolean creado) {

  public ResultadoAnuncio {
    if (anuncio == null) {
      throw new IllegalArgumentException("A result requires its announcement");
    }
  }
}
