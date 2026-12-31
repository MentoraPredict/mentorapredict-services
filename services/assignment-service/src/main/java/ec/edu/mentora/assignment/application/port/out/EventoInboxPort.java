package ec.edu.mentora.assignment.application.port.out;

import java.util.UUID;

/** Output port of the processed-event inbox. */
public interface EventoInboxPort {

  /**
   * Marks the envelope event as processed for the current tenant.
   *
   * @return true when the event is new, false when a previous delivery already processed it
   */
  boolean intentarMarcar(UUID eventoId);
}
