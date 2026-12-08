package ec.edu.mentora.classroom.application.evento;

import java.util.Objects;

/**
 * One parsed message: its envelope and its payload.
 *
 * @param <T> payload type of the event
 */
public record Sobre<T>(EventoCabecera cabecera, T datos) {

  public Sobre {
    Objects.requireNonNull(cabecera, "cabecera");
    Objects.requireNonNull(datos, "datos");
  }
}
