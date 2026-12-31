package ec.edu.mentora.assignment.application.port.out;

/** Output port of the transactional outbox. */
public interface EventoOutboxPort {

  /** Writes the event in the current transaction, next to the change that produced it. */
  void guardar(OutboxEvent evento);
}
