package ec.edu.mentora.aud.domain.record;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * What the service is asked to record. The chain gives it its number, its hashes and the time it
 * was recorded; nothing the caller says about those counts.
 *
 * @param tenantId the institution
 * @param id the id of the event that produced the entry; a repeated delivery has the same id
 * @param kind access or change
 * @param origin reported by the producer or derived by this service
 * @param producer the service that published it, such as {@code people-service}
 * @param producerSequence the number of the entry among those the producer published for this
 *     institution; only reported entries have one
 * @param actorType who acted
 * @param actorId the user or service; absent when the system acted
 * @param resourceType the kind of resource read or changed
 * @param resourceId the resource
 * @param purpose the declared purpose
 * @param result whether it went through
 * @param occurredAt when it happened, as the producer saw it
 * @param changes the fields that changed; only in changes
 * @param details data of the source, without personal data
 * @param schemaVersion the shape of the details of this source
 */
public record AuditEntry(
    UUID tenantId,
    UUID id,
    RecordKind kind,
    RecordOrigin origin,
    String producer,
    @Nullable Long producerSequence,
    ActorType actorType,
    @Nullable UUID actorId,
    String resourceType,
    UUID resourceId,
    String purpose,
    RecordResult result,
    Instant occurredAt,
    List<FieldChange> changes,
    Map<String, Object> details,
    int schemaVersion) {
  private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_.:-]{1,64}");

  public AuditEntry {
    requireCode("producer", producer);
    requireCode("resourceType", resourceType);
    requireCode("purpose", purpose);
    if ((origin == RecordOrigin.REPORTED) != (producerSequence != null)) {
      throw new IllegalArgumentException("Only reported entries have a producer sequence");
    }
    if (producerSequence != null && producerSequence < 1) {
      throw new IllegalArgumentException("A producer sequence starts at 1");
    }
    if ((actorType == ActorType.SYSTEM) != (actorId == null)) {
      throw new IllegalArgumentException("Only the system acts without an actor id");
    }
    if (!changes.isEmpty() && kind != RecordKind.CHANGE) {
      throw new IllegalArgumentException("Only a change lists changed fields");
    }
    if (schemaVersion < 1) {
      throw new IllegalArgumentException("A schema version starts at 1");
    }
    changes = List.copyOf(changes);
    details = Map.copyOf(details);
  }

  private static void requireCode(String name, String value) {
    if (!CODE.matcher(value).matches()) {
      throw new IllegalArgumentException(
          name + " must be 1 to 64 letters, digits, dots, colons, hyphens or underscores");
    }
  }
}
