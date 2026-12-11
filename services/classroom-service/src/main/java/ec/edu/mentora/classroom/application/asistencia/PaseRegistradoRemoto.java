package ec.edu.mentora.classroom.application.asistencia;

import ec.edu.mentora.classroom.application.asistencia.ResultadoSincronizacionRemota.ResultadoItemRemoto;
import java.util.List;

/** Session and per-item result of a registered roll call. */
public record PaseRegistradoRemoto(
    PaseDeListaRemoto pase, boolean replayed, List<ResultadoItemRemoto> resultados) {

  public PaseRegistradoRemoto {
    resultados = List.copyOf(resultados);
  }
}
