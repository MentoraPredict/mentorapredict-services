package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Result of an offline roll call synchronization. */
public record ResultadoSincronizacionRemota(
    boolean replayed, List<ResultadoItemRemoto> resultados) {

  public ResultadoSincronizacionRemota {
    resultados = List.copyOf(resultados);
  }

  /** Outcome of one synchronized record. */
  public record ResultadoItemRemoto(UUID estudianteId, @Nullable UUID registroId, String estado) {}
}
