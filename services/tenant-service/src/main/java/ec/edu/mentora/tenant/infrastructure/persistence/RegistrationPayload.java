package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.tenant.domain.institution.InstitutionRegistered;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the outbox keeps of an {@link InstitutionRegistered}: the facts as they were when the
 * institution was registered, so a later correction does not change an event that is still waiting.
 *
 * @param amie the AMIE at the moment
 * @param name the name at the moment
 * @param contractedModules codes of the contracted modules
 * @param startDate the registration day, as {@code YYYY-MM-DD}
 */
record RegistrationPayload(
    String amie, String name, List<String> contractedModules, LocalDate startDate) {
  /** The value of {@code event_type} for a registration. */
  static final String TYPE = "INSTITUTION_REGISTERED";

  private static final JsonMapper JSON = JsonMapper.builder().build();

  static RegistrationPayload of(InstitutionRegistered event) {
    return new RegistrationPayload(
        event.amie(), event.name(), event.contractedModules(), event.startDate());
  }

  static RegistrationPayload read(String json) {
    return JSON.readValue(json, RegistrationPayload.class);
  }

  String write() {
    return JSON.writeValueAsString(this);
  }

  InstitutionRegistered toEvent(UUID eventId, Instant occurredAt) {
    return new InstitutionRegistered(eventId, amie, name, contractedModules, startDate, occurredAt);
  }
}
