package ec.edu.mentora.assignment.application;

import ec.edu.mentora.platform.error.DomainException;

/** Raised when If-Match does not match the current assignment version (HTTP 412). */
public final class VersionDesactualizadaException extends DomainException {

  private static final long serialVersionUID = 1L;

  public VersionDesactualizadaException(long esperada, long actual) {
    super(
        "ASG-VERSION-DESACTUALIZADA",
        "La versión de la tarea cambió: se esperaba " + esperada + " pero la actual es " + actual);
  }
}
