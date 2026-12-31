package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.application.port.out.EventoInboxPort;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** In-memory inbox that deduplicates by envelope event id. */
@SuppressWarnings("checkstyle:VisibilityModifier") // Fakes expose their state to the tests.
final class InboxEnMemoria implements EventoInboxPort {

  final Set<UUID> procesados = new LinkedHashSet<>();

  @Override
  public boolean intentarMarcar(UUID eventoId) {
    return procesados.add(eventoId);
  }
}
