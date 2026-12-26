package ec.edu.mentora.content.application;

import ec.edu.mentora.platform.error.DomainException;

/** Raised when If-Match does not match the current content version (HTTP 412). */
public final class VersionDesactualizadaException extends DomainException {

  private static final long serialVersionUID = 1L;

  public VersionDesactualizadaException(long esperada, long actual) {
    super(
        "VERSION_DESACTUALIZADA",
        "The content version changed: expected " + esperada + " but the current one is " + actual);
  }
}
