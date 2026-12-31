package ec.edu.mentora.assignment.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Input of the assignment creation use case. */
@SuppressWarnings("checkstyle:ParameterNumber")
public record CrearTareaCommand(
    UUID aulaId,
    @Nullable UUID unidadId,
    String titulo,
    @Nullable String descripcion,
    BigDecimal puntajeMaximo,
    Instant venceEn,
    boolean permiteEntregaTardia,
    boolean borrador,
    @Nullable List<CriterioRubricaCommand> rubrica) {

  public CrearTareaCommand {
    rubrica = rubrica == null ? null : List.copyOf(rubrica);
  }
}
