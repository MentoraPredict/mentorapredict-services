package ec.edu.mentora.attendance.application;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Result of applying an offline roll call batch. */
public record ResultadoSincronizacion(boolean replayed, List<ResultadoItem> resultados) {

  public ResultadoSincronizacion {
    resultados = List.copyOf(resultados);
  }

  /** Outcome of one item of the batch. */
  public record ResultadoItem(
      UUID estudianteId, @Nullable UUID registroId, EstadoSincronizacion estado) {}

  /** Whether the item created a row, matched an existing row or conflicted with it. */
  public enum EstadoSincronizacion {
    CREATED,
    ALREADY_RECORDED,
    CONFLICT
  }
}
