package ec.edu.mentora.aud.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.Entries;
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
import org.junit.jupiter.api.Test;

/** The rules an entry keeps before it reaches the database, which keeps the same ones. */
class AuditEntryTest {
  private final UUID tenant = UUID.randomUUID();

  @Test
  void aReportedEntryNeedsItsProducerSequence() {
    assertThatThrownBy(() -> entry(RecordOrigin.REPORTED, null, ActorType.USER, UUID.randomUUID()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("producer sequence");
  }

  @Test
  void aDerivedEntryHasNoProducerSequence() {
    assertThatThrownBy(() -> entry(RecordOrigin.DERIVED, 1L, ActorType.USER, UUID.randomUUID()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theSequenceStartsAtOne() {
    assertThatThrownBy(() -> entry(RecordOrigin.REPORTED, 0L, ActorType.USER, UUID.randomUUID()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void onlyTheSystemActsWithoutAnActor() {
    assertThatThrownBy(() -> entry(RecordOrigin.REPORTED, 1L, ActorType.USER, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> entry(RecordOrigin.REPORTED, 1L, ActorType.SYSTEM, UUID.randomUUID()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(entry(RecordOrigin.REPORTED, 1L, ActorType.SYSTEM, null).actorId()).isNull();
  }

  @Test
  void codesCannotCarryTheSeparatorOfTheHashOrBeLong() {
    for (String code : List.of("", "a b", "STU\u001fDENT", "A".repeat(65), "ñ")) {
      assertThatThrownBy(() -> withResourceType(code))
          .as(code)
          .isInstanceOf(IllegalArgumentException.class);
    }
    assertThat(withResourceType("STUDENT.GRADE:v1_a-b").resourceType())
        .isEqualTo("STUDENT.GRADE:v1_a-b");
  }

  @Test
  void onlyAChangeListsChangedFields() {
    List<FieldChange> changes = List.of(new FieldChange("phone", null, null, null, "x"));
    assertThatThrownBy(() -> withChanges(RecordKind.ACCESS, changes))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(withChanges(RecordKind.CHANGE, changes).changes()).hasSize(1);
  }

  @Test
  void fingerprintsAreSixtyFourHexadecimalCharacters() {
    assertThatThrownBy(() -> new FieldChange("phone", "abc", null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new FieldChange("phone", "a".repeat(64), "0".repeat(64), null, null).field())
        .isEqualTo("phone");
  }

  private AuditEntry entry(
      RecordOrigin origin, @Nullable Long sequence, ActorType actorType, @Nullable UUID actorId) {
    return new AuditEntry(
        tenant,
        UUID.randomUUID(),
        RecordKind.ACCESS,
        origin,
        "people-service",
        sequence,
        actorType,
        actorId,
        "STUDENT",
        UUID.randomUUID(),
        "READ_PROFILE",
        RecordResult.ALLOWED,
        Entries.AT,
        List.of(),
        Map.of(),
        1);
  }

  private AuditEntry withResourceType(String resourceType) {
    return new AuditEntry(
        tenant,
        UUID.randomUUID(),
        RecordKind.ACCESS,
        RecordOrigin.REPORTED,
        "people-service",
        1L,
        ActorType.USER,
        UUID.randomUUID(),
        resourceType,
        UUID.randomUUID(),
        "READ_PROFILE",
        RecordResult.ALLOWED,
        Entries.AT,
        List.of(),
        Map.of(),
        1);
  }

  private AuditEntry withChanges(RecordKind kind, List<FieldChange> changes) {
    return new AuditEntry(
        tenant,
        UUID.randomUUID(),
        kind,
        RecordOrigin.REPORTED,
        "people-service",
        1L,
        ActorType.USER,
        UUID.randomUUID(),
        "STUDENT",
        UUID.randomUUID(),
        "CHANGE_PHONE",
        RecordResult.ALLOWED,
        Entries.AT,
        changes,
        Map.of(),
        1);
  }
}
