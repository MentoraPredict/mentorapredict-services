package ec.edu.mentora.attendance.application;

import ec.edu.mentora.attendance.application.ResultadoSincronizacion.ResultadoItem;
import ec.edu.mentora.attendance.domain.SesionAsistencia;
import java.util.List;

/** Session and per-item result of a registered roll call. */
public record PaseRegistrado(
    SesionAsistencia sesion, boolean replayed, List<ResultadoItem> resultados) {

  public PaseRegistrado {
    resultados = List.copyOf(resultados);
  }
}
