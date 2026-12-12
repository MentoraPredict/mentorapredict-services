package ec.edu.mentora.aud;

import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Entries for the tests. */
public final class Entries {
  public static final Instant AT = Instant.parse("2026-12-11T15:00:00Z");

  private Entries() {}

  /** An access that a service reported. */
  public static AuditEntry reported(UUID tenant, UUID id, String producer, long sequence) {
    return reported(tenant, id, producer, sequence, UUID.randomUUID(), AT);
  }

  /** An access by a given actor, at a given time. */
  @SuppressWarnings("checkstyle:ParameterNumber") // A test fixture that names what varies.
  public static AuditEntry reported(
      UUID tenant, UUID id, String producer, long sequence, UUID actor, Instant at) {
    return new AuditEntry(
        tenant,
        id,
        RecordKind.ACCESS,
        RecordOrigin.REPORTED,
        producer,
        sequence,
        ActorType.USER,
        actor,
        "STUDENT",
        UUID.randomUUID(),
        "READ_PROFILE",
        RecordResult.ALLOWED,
        at,
        List.of(),
        Map.of(),
        1);
  }
}
