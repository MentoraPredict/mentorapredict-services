package ec.edu.mentora.content.application;

import ec.edu.mentora.platform.error.DomainException;

/** Raised when a content references a file that is not released by the antivirus (HTTP 409). */
public final class ArchivoEnCuarentenaException extends DomainException {

  private static final long serialVersionUID = 1L;

  public ArchivoEnCuarentenaException(String detalle) {
    super("ARCHIVO_EN_CUARENTENA", detalle);
  }
}
