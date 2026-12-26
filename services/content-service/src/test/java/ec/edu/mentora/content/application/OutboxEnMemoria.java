package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.EventoOutboxPort;
import ec.edu.mentora.content.application.port.out.OutboxEvent;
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
