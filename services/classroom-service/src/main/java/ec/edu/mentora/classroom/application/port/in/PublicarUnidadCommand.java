package ec.edu.mentora.classroom.application.port.in;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Command that publishes a unit in a classroom. */
public record PublicarUnidadCommand(
    String titulo,
    @Nullable String descripcion,
    @Nullable Integer orden,
    @Nullable LocalDate iniciaEn,
    @Nullable LocalDate terminaEn) {

  public PublicarUnidadCommand {
    if (titulo == null || titulo.isBlank()) {
      throw new IllegalArgumentException("The unit title is required");
    }
    if (orden != null && orden <= 0) {
      throw new IllegalArgumentException("The unit position must be positive");
    }
  }
}
