package ec.edu.mentora.classroom.application.port.out;

import ec.edu.mentora.classroom.application.evento.ConsumidorAul;
import ec.edu.mentora.classroom.application.evento.EventoCabecera;

/** Inbox of consumed messages: a redelivery of the same event is a no-op. */
public interface RegistroEventos {

  /**
   * Records the event for the consumer.
   *
   * @return {@code true} when the event had not been processed by this consumer
   */
  boolean registrar(EventoCabecera cabecera, ConsumidorAul consumidor);
}
