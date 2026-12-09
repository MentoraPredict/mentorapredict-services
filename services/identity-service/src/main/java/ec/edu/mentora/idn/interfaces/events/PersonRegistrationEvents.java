package ec.edu.mentora.idn.interfaces.events;

import ec.edu.mentora.idn.domain.account.PersonRegistration;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads the events of the topic as the account events contract defines them. */
final class PersonRegistrationEvents {
  private final UUID institutionId;
  private final JsonMapper json = JsonMapper.builder().build();

  PersonRegistrationEvents(UUID institutionId) {
    this.institutionId = institutionId;
  }

  /**
   * Empty for a message that is not a registration snapshot of this institution.
   *
   * @throws IllegalArgumentException when it is one and its content is not valid
   */
  Optional<PersonRegistration> read(@Nullable String key, @Nullable String payload) {
    if (payload == null) {
      return Optional.empty();
    }
    JsonNode event = json.readTree(payload);
    if (!isRegistrationSnapshot(event)) {
      return Optional.empty();
    }
    JsonNode data = event.path("data");
    JsonNode registered = data.path("registered");
    JsonNode revision = data.path("revision");
    if (!registered.isBoolean() || !revision.isIntegralNumber() || !revision.canConvertToLong()) {
      throw new IllegalArgumentException("Invalid person registration snapshot");
    }
    String personText = data.path("personId").asString();
    UUID personId = UUID.fromString(personText);
    if (!personId.toString().equals(personText) || !(institutionId + ":" + personId).equals(key)) {
      throw new IllegalArgumentException("Invalid person registration key");
    }
    return Optional.of(new PersonRegistration(personId, revision.asLong(), registered.asBoolean()));
  }

  private boolean isRegistrationSnapshot(JsonNode event) {
    return "1.0".equals(event.path("specversion").asString())
        && "EVT-PEO-PersonaRegistroActualizado".equals(event.path("type").asString())
        && "urn:mentora:people-service".equals(event.path("source").asString())
        && institutionId.toString().equals(event.path("tenantid").asString());
  }
}
