package ec.edu.mentora.peo.domain;

import java.util.UUID;

public final class PersonaNoEncontradaException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public PersonaNoEncontradaException(UUID id) {
    super("Person not found: " + id);
  }
}
