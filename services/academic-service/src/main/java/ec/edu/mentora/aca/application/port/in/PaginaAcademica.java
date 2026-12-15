package ec.edu.mentora.aca.application.port.in;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Immutable page and last returned ID when another page exists. */
public record PaginaAcademica<T>(List<T> elementos, Optional<UUID> siguiente) {
  public PaginaAcademica {
    elementos = List.copyOf(elementos);
    Objects.requireNonNull(siguiente, "Next cursor is required");
  }
}
