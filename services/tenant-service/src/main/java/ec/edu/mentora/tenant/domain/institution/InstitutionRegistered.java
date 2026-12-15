package ec.edu.mentora.tenant.domain.institution;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The institution was registered: its data became complete. It happens once.
 *
 * @param eventId identifier of the event, the same on a retry
 * @param amie the AMIE it had when it was registered
 * @param name the name it had when it was registered
 * @param contractedModules codes of the modules it has contracted
 * @param startDate day of the registration in the school calendar zone
 * @param occurredAt when the registration was saved
 */
public record InstitutionRegistered(
    UUID eventId,
    String amie,
    String name,
    List<String> contractedModules,
    LocalDate startDate,
    Instant occurredAt)
    implements TenantEvent {

  /** Keeps its own copy of the modules, so the event does not change after it is saved. */
  public InstitutionRegistered {
    contractedModules = List.copyOf(contractedModules);
  }
}
