package ec.edu.mentora.aud.application.translation;

import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What every translator shares: the entry of a change that the event announces. */
final class DerivedEntry {
  private static final String SOURCE_PREFIX = "urn:mentora:";

  private DerivedEntry() {}

  /**
   * What changed in a resource.
   *
   * @param resourceType the kind of resource
   * @param resourceId the resource
   * @param purpose why the change happened
   * @param changes the fields that changed
   * @param details extra data of the event
   */
  record Change(
      String resourceType,
      UUID resourceId,
      String purpose,
      List<FieldChange> changes,
      Map<String, Object> details) {}

  /** A change that went through. The event carries no actor unless the envelope names one. */
  static AuditEntry change(BusinessEvent event, Change change) {
    String resourceType = change.resourceType();
    UUID resourceId = change.resourceId();
    String purpose = change.purpose();
    List<FieldChange> changes = change.changes();
    Map<String, Object> details = change.details();
    return new AuditEntry(
        event.tenantId(),
        event.id(),
        RecordKind.CHANGE,
        RecordOrigin.DERIVED,
        producerOf(event.source()),
        null,
        event.actorId() == null ? ActorType.SYSTEM : ActorType.USER,
        event.actorId(),
        resourceType,
        resourceId,
        purpose,
        RecordResult.ALLOWED,
        event.time(),
        changes,
        details,
        1);
  }

  static String producerOf(String source) {
    if (!source.startsWith(SOURCE_PREFIX)) {
      throw new IllegalArgumentException("The source of an event is urn:mentora:<service>");
    }
    return source.substring(SOURCE_PREFIX.length());
  }

  static UUID uuid(Map<String, Object> data, String key) {
    String text = text(data, key);
    UUID value = UUID.fromString(text);
    if (!value.toString().equals(text)) {
      throw new IllegalArgumentException(key + " must be a lower case UUID");
    }
    return value;
  }

  /** A text that the event may leave out. */
  static @Nullable String optionalText(Map<String, Object> data, String key) {
    return data.containsKey(key) ? text(data, key) : null;
  }

  static String text(Map<String, Object> data, String key) {
    if (data.get(key) instanceof String text && !text.isBlank()) {
      return text;
    }
    throw new IllegalArgumentException("The event data needs " + key);
  }
}
