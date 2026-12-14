package ec.edu.mentora.attendance.application.port.in;

import ec.edu.mentora.attendance.application.evento.TopicoAtt;

/** One consumer of a Module A/B topic. */
public interface ConsumidorTopico {

  TopicoAtt topico();

  /**
   * Applies one message.
   *
   * @return {@code true} when the message was applied and {@code false} when it was a duplicate
   */
  boolean consumir(String mensaje);
}
