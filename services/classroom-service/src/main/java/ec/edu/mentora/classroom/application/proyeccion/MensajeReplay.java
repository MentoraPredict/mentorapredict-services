package ec.edu.mentora.classroom.application.proyeccion;

import java.util.Objects;

/** One raw message read from a topic during a replay. */
public record MensajeReplay(long offset, String valor) {

  public MensajeReplay {
    Objects.requireNonNull(valor, "valor");
    if (offset < 0) {
      throw new IllegalArgumentException("The offset cannot be negative");
    }
  }
}
