package ec.edu.mentora.idn.infrastructure.persistence;

import java.util.UUID;

/** An account event waiting in an outbox. The event ID stays the same on a retry. */
public record OutboxEvent(UUID eventId, UUID personId, UUID accountId, String occurredAt) {}
