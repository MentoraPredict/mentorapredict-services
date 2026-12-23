package ec.edu.mentora.aud.interfaces.events;

import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the CloudEvents 1.0 envelopes of the platform, as audit-record-events-v1 defines them.
 * Everything that is not as the contract says is refused with an {@link IllegalArgumentException},
 * so the listener can count it instead of storing a doubtful record.
 */
final class CloudEvents {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final Pattern AUDIT_TYPE =
      Pattern.compile(
          "EVT-[A-Z]{3}-(AccesoDatosPersonalesRegistrado|CambioDatosPersonalesRegistrado)");
  // Possessive: a long source must not overflow the stack by backtracking. The hyphen separates the
  // words, so giving nothing back changes no result.
  private static final Pattern SOURCE = Pattern.compile("urn:mentora:[a-z0-9]++(?:-[a-z0-9]++)*+");
  private static final String CHANGE_SUFFIX = "CambioDatosPersonalesRegistrado";

  private CloudEvents() {}

  /** An entry that a service published to the audit topic. */
  static AuditEntry auditEntry(@Nullable String key, @Nullable String payload) {
    JsonNode event = envelope(payload);
    String type = event.path("type").asString();
    if (!AUDIT_TYPE.matcher(type).matches()) {
      throw new IllegalArgumentException("The type of the event is not an audit record");
    }
    UUID tenant = uuid(event, "tenantid");
    JsonNode data = event.path("data");
    UUID resourceId = uuid(data, "resourceId");
    if (!(tenant + ":" + resourceId).equals(key)) {
      throw new IllegalArgumentException("The key is not <tenant>:<resource>");
    }
    String source = source(event);
    return new AuditEntry(
        tenant,
        uuid(event, "id"),
        type.endsWith(CHANGE_SUFFIX) ? RecordKind.CHANGE : RecordKind.ACCESS,
        RecordOrigin.REPORTED,
        source.substring("urn:mentora:".length()),
        producerSequence(event),
        ActorType.valueOf(data.path("actorType").asString()),
        data.has("actorId") ? uuid(data, "actorId") : null,
        data.path("resourceType").asString(),
        resourceId,
        data.path("purpose").asString(),
        RecordResult.valueOf(data.path("result").asString()),
        instant(event, "time"),
        changes(data),
        details(data),
        1);
  }

  /** A business event of another service, whatever its type. */
  static BusinessEvent businessEvent(@Nullable String payload) {
    JsonNode event = envelope(payload);
    return new BusinessEvent(
        uuid(event, "id"),
        event.path("type").asString(),
        source(event),
        uuid(event, "tenantid"),
        instant(event, "time"),
        event.has("actor") ? uuid(event, "actor") : null,
        details(event, "data"));
  }

  private static JsonNode envelope(@Nullable String payload) {
    if (payload == null) {
      throw new IllegalArgumentException("The message has no value");
    }
    JsonNode event;
    try {
      event = JSON.readTree(payload);
    } catch (JacksonException invalid) {
      throw new IllegalArgumentException("The message is not JSON", invalid);
    }
    if (!"1.0".equals(event.path("specversion").asString())) {
      throw new IllegalArgumentException("The message is not a CloudEvents 1.0 envelope");
    }
    return event;
  }

  private static String source(JsonNode event) {
    String source = event.path("source").asString();
    if (!SOURCE.matcher(source).matches()) {
      throw new IllegalArgumentException("The source is not urn:mentora:<service>");
    }
    return source;
  }

  private static UUID uuid(JsonNode node, String name) {
    String text = node.path(name).asString();
    UUID value = UUID.fromString(text);
    if (!value.toString().equals(text)) {
      throw new IllegalArgumentException(name + " is not a lower case UUID");
    }
    return value;
  }

  private static Instant instant(JsonNode node, String name) {
    try {
      return Instant.parse(node.path(name).asString());
    } catch (DateTimeParseException invalid) {
      throw new IllegalArgumentException(name + " is not a UTC instant", invalid);
    }
  }

  private static long producerSequence(JsonNode event) {
    try {
      return Long.parseLong(event.path("producerseq").asString());
    } catch (NumberFormatException invalid) {
      throw new IllegalArgumentException("producerseq is not a whole number", invalid);
    }
  }

  private static List<FieldChange> changes(JsonNode data) {
    if (!data.has("changes")) {
      return List.of();
    }
    List<Map<String, Object>> raw =
        JSON.convertValue(data.path("changes"), new TypeReference<List<Map<String, Object>>>() {});
    List<FieldChange> changes = new ArrayList<>();
    for (Map<String, Object> item : raw) {
      changes.add(
          new FieldChange(
              item.get("field") instanceof String field ? field : "",
              text(item, "beforeFingerprint"),
              text(item, "afterFingerprint"),
              text(item, "before"),
              text(item, "after")));
    }
    return changes;
  }

  private static Map<String, Object> details(JsonNode data) {
    return details(data, "details");
  }

  private static Map<String, Object> details(JsonNode parent, String name) {
    if (!parent.has(name)) {
      return Map.of();
    }
    return JSON.convertValue(parent.path(name), new TypeReference<Map<String, Object>>() {});
  }

  private static @Nullable String text(Map<String, Object> item, String key) {
    return item.get(key) instanceof String value ? value : null;
  }
}
