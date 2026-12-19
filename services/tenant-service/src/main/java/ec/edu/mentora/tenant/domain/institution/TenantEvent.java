package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.util.UUID;

/**
 * A fact about the institution that other services learn about. It is saved in the same transaction
 * as the change that caused it, and its identifier stays the same on every delivery.
 */
public sealed interface TenantEvent
    permits ModuleSwitched, InstitutionRegistered, ParameterChanged {

  /** Identifier of the event, the same on a retry. */
  UUID eventId();

  /** When the change was saved. */
  Instant occurredAt();
}
