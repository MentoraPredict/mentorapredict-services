package ec.edu.mentora.assignment.application;

import ec.edu.mentora.platform.error.ValidationException;

/** Validation of the {@code Idempotency-Key} header shared by the POST use cases of ASG. */
public final class ClavesIdempotencia {

  private static final int LONGITUD_MAXIMA = 100;

  private ClavesIdempotencia() {}

  /** Trims and validates the key, rejecting an empty or oversized value. */
  public static String validar(String clave) {
    String limpia = clave == null ? "" : clave.trim();
    if (limpia.isEmpty() || limpia.length() > LONGITUD_MAXIMA) {
      throw new ValidationException(
          "ASG-IDEMPOTENCIA",
          "El encabezado Idempotency-Key debe tener entre 1 y " + LONGITUD_MAXIMA + " caracteres");
    }
    return limpia;
  }
}
