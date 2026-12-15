package ec.edu.mentora.peo;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.domain.Persona;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Creates synthetic events for transaction tests. */
final class EventoOutboxPrueba {
  private EventoOutboxPrueba() {}

  static EventoPeo crear(UUID eventId, UUID tenant) {
    return new EventoPeo(
        eventId,
        tenant,
        "synthetic",
        "EVT-PEO-PersonaRegistrada",
        "synthetic",
        1,
        Instant.now(),
        Map.of("personaId", "synthetic", "estado", "ACTIVA"));
  }

  static Persona persona(UUID id) {
    return Persona.registrar(id, new byte[] {1});
  }
}
