package ec.edu.mentora.assignment.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Partial changes of an assignment; null fields keep their current value. */
public record ActualizarTareaCommand(
    @Nullable String titulo,
    @Nullable String descripcion,
    @Nullable BigDecimal puntajeMaximo,
    @Nullable Instant venceEn,
    @Nullable Boolean permiteEntregaTardia,
    @Nullable List<CriterioRubricaCommand> rubrica) {

  public ActualizarTareaCommand {
    rubrica = rubrica == null ? null : List.copyOf(rubrica);
  }
}
