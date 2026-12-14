package ec.edu.mentora.aca.infrastructure.outbox;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

record EventoReservado(
    UUID tenant,
    UUID id,
    UUID reserva,
    String agregadoTipo,
    UUID agregado,
    long version,
    String tipo,
    int schemaVersion,
    Instant instante,
    Optional<String> correlacion,
    String payload) {}
