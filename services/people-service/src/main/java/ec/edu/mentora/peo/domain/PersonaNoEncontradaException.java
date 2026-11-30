package ec.edu.mentora.peo.domain;

import java.util.UUID;

public final class PersonaNoEncontradaException extends RuntimeException {
  public PersonaNoEncontradaException(UUID id) {
    super("Person not found: " + id);
  }
}
