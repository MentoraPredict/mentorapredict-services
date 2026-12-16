package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What applies for a parameter from a day on changed: a version was added, or one that had not
 * started was archived.
 *
 * @param eventId identifier of the event, the same on a retry
 * @param code the parameter
 * @param change what was done
 * @param validFrom the first day the change applies
 * @param previousValue what applied on that day before, as JSON; null when nothing did
 * @param newValue what applies on that day now, as JSON; null when nothing does
 * @param actorId who made the change, when the token identifies a person
 * @param occurredAt when it was saved
 */
public record ParameterChanged(
    UUID eventId,
    String code,
    Change change,
    LocalDate validFrom,
    @Nullable String previousValue,
    @Nullable String newValue,
    @Nullable UUID actorId,
    Instant occurredAt)
    implements TenantEvent {

  /** What was done to the versions of the parameter. */
  public enum Change {
    VERSION_ADDED,
    VERSION_ARCHIVED
  }
}
