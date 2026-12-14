package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.tenant.domain.institution.ParameterChanged;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** What a change of parameter keeps in the outbox, besides its identifier and its instant. */
record ParameterPayload(
    String code,
    ParameterChanged.Change change,
    LocalDate validFrom,
    @Nullable String previousValue,
    @Nullable String newValue,
    @Nullable UUID actorId) {
  static final String TYPE = "PARAMETER_CHANGED";

  private static final JsonMapper JSON = JsonMapper.builder().build();

  static ParameterPayload of(ParameterChanged event) {
    return new ParameterPayload(
        event.code(),
        event.change(),
        event.validFrom(),
        event.previousValue(),
        event.newValue(),
        event.actorId());
  }

  static ParameterPayload read(String json) {
    return JSON.readValue(json, ParameterPayload.class);
  }

  String write() {
    return JSON.writeValueAsString(this);
  }

  ParameterChanged toEvent(UUID eventId, Instant occurredAt) {
    return new ParameterChanged(
        eventId, code, change, validFrom, previousValue, newValue, actorId, occurredAt);
  }
}
