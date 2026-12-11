package ec.edu.mentora.classroom.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Announcement published in a classroom.
 *
 * <p>The full text stays in the classroom. The event of the aggregate carries only the summary
 * fields, so the messaging service decides how and to whom it notifies.
 */
public record Anuncio(
    UUID id,
    UUID aulaId,
    UUID autorId,
    String titulo,
    String contenido,
    boolean fijado,
    Instant publicadoEn,
    Instant actualizadoEn) {

  public Anuncio {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(aulaId, "aulaId");
    Objects.requireNonNull(autorId, "autorId");
    Objects.requireNonNull(titulo, "titulo");
    Objects.requireNonNull(contenido, "contenido");
    Objects.requireNonNull(publicadoEn, "publicadoEn");
    Objects.requireNonNull(actualizadoEn, "actualizadoEn");
    if (titulo.isBlank() || contenido.isBlank()) {
      throw new IllegalArgumentException("The announcement title and content cannot be blank");
    }
  }
}
