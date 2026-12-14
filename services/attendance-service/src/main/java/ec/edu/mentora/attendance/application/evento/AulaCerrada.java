package ec.edu.mentora.attendance.application.evento;

import java.util.Objects;
import java.util.UUID;

/** Payload of {@code AulaCerrada}. */
public record AulaCerrada(UUID aulaId, long cerradaEn, UUID cerradaPor) {

  public AulaCerrada {
    Objects.requireNonNull(aulaId, "aulaId");
  }
}
