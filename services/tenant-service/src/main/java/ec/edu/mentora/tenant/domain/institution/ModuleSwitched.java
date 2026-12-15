package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.util.UUID;

/**
 * A module that was turned on or off. It is the fact that other services learn about, so its
 * identifier stays the same on every delivery.
 *
 * @param eventId identifier of the event, the same on a retry
 * @param code code of the module
 * @param enabled true when it was turned on, false when it was turned off
 * @param occurredAt when the change was saved
 */
public record ModuleSwitched(UUID eventId, String code, boolean enabled, Instant occurredAt)
    implements TenantEvent {}
