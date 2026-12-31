package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.EventoOutboxPort;
import ec.edu.mentora.assignment.application.port.out.OutboxEvent;
import java.util.ArrayList;
import java.util.List;

/** In-memory transactional outbox. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class OutboxEnMemoria implements EventoOutboxPort {

  final List<OutboxEvent> eventos = new ArrayList<>();

  @Override
  public void guardar(OutboxEvent evento) {
    eventos.add(evento);
  }
}
