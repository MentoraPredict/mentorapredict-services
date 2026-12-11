package ec.edu.mentora.classroom.application.asistencia;

import java.util.List;

/** Session of a roll call together with its explicit records. */
public record PaseDeListaDetalleRemoto(
    PaseDeListaRemoto pase, List<RegistroAsistenciaRemoto> registros) {

  public PaseDeListaDetalleRemoto {
    registros = List.copyOf(registros);
  }
}
