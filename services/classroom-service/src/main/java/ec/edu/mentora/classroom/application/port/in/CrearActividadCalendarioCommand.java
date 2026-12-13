package ec.edu.mentora.classroom.application.port.in;

import ec.edu.mentora.classroom.domain.TipoActividadCalendario;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Command that adds an entry to the calendar of a classroom. */
public record CrearActividadCalendarioCommand(
    String titulo,
    @Nullable String descripcion,
    TipoActividadCalendario tipo,
    Instant inicioEn,
    Instant finEn,
    boolean todoElDia) {

  public CrearActividadCalendarioCommand {
    if (titulo == null || titulo.isBlank()) {
      throw new IllegalArgumentException("The calendar entry title is required");
    }
    if (tipo == null || inicioEn == null || finEn == null) {
      throw new IllegalArgumentException("The calendar entry type and dates are required");
    }
    if (finEn.isBefore(inicioEn)) {
      throw new IllegalArgumentException("A calendar entry cannot end before it starts");
    }
  }
}
