package ec.edu.mentora.classroom.application.port.in;

import ec.edu.mentora.classroom.application.evento.TopicoAul;

/**
 * Input port of a topic consumer.
 *
 * <p>The implementation is transactional: the inbox row and the projection writes either commit
 * together or do not happen at all.
 */
public interface ConsumidorTopico {

  /** Topic handled by this consumer. */
  TopicoAul topico();

  /**
   * Applies one message.
   *
   * @return {@code true} when the message was new for this consumer
   */
  boolean consumir(String mensaje);
}
