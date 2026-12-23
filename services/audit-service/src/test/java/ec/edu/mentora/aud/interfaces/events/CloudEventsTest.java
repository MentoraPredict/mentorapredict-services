package ec.edu.mentora.aud.interfaces.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The envelopes that reach the service, as the event contract defines them. */
class CloudEventsTest {
  private final UUID tenant = UUID.randomUUID();
  private final UUID eventId = UUID.randomUUID();
  private final UUID actor = UUID.randomUUID();
  private final UUID resource = UUID.randomUUID();

  @Test
  void anAccessRecordIsReadWithItsProducerAndSequence() {
    AuditEntry entry = CloudEvents.auditEntry(tenant + ":" + resource, access("5"));

    assertThat(entry.tenantId()).isEqualTo(tenant);
    assertThat(entry.id()).isEqualTo(eventId);
    assertThat(entry.kind()).isEqualTo(RecordKind.ACCESS);
    assertThat(entry.origin()).isEqualTo(RecordOrigin.REPORTED);
    assertThat(entry.producer()).isEqualTo("people-service");
    assertThat(entry.producerSequence()).isEqualTo(5L);
    assertThat(entry.actorType()).isEqualTo(ActorType.USER);
    assertThat(entry.actorId()).isEqualTo(actor);
    assertThat(entry.resourceType()).isEqualTo("STUDENT");
    assertThat(entry.resourceId()).isEqualTo(resource);
    assertThat(entry.purpose()).isEqualTo("READ_PROFILE");
    assertThat(entry.result()).isEqualTo(RecordResult.ALLOWED);
    assertThat(entry.occurredAt()).isEqualTo(Instant.parse("2026-12-11T15:00:00Z"));
    assertThat(entry.changes()).isEmpty();
  }

  @Test
  void aChangeRecordCarriesFingerprintsAndDetails() {
    String fingerprint = "ab".repeat(32);
    String payload =
        envelope(
            "EVT-PEO-CambioDatosPersonalesRegistrado",
            "7",
            "\"actorType\":\"USER\",\"actorId\":\""
                + actor
                + "\",\"resourceType\":\"STUDENT\",\"resourceId\":\""
                + resource
                + "\",\"purpose\":\"CHANGE_PHONE\",\"result\":\"ALLOWED\","
                + "\"changes\":[{\"field\":\"phone\",\"beforeFingerprint\":\""
                + fingerprint
                + "\",\"afterFingerprint\":\""
                + fingerprint
                + "\"}],\"details\":{\"channel\":\"web\"}");

    AuditEntry entry = CloudEvents.auditEntry(tenant + ":" + resource, payload);

    assertThat(entry.kind()).isEqualTo(RecordKind.CHANGE);
    assertThat(entry.changes())
        .singleElement()
        .satisfies(
            change -> {
              assertThat(change.field()).isEqualTo("phone");
              assertThat(change.beforeFingerprint()).isEqualTo(fingerprint);
              assertThat(change.before()).isNull();
            });
    assertThat(entry.details()).containsEntry("channel", "web");
  }

  @Test
  void aSystemEntryHasNoActor() {
    String payload =
        envelope(
            "EVT-GRD-AccesoDatosPersonalesRegistrado",
            "1",
            "\"actorType\":\"SYSTEM\",\"resourceType\":\"GRADE\",\"resourceId\":\""
                + resource
                + "\",\"purpose\":\"NIGHTLY_REPORT\",\"result\":\"ALLOWED\"");

    assertThat(CloudEvents.auditEntry(tenant + ":" + resource, payload).actorId()).isNull();
  }

  @Test
  void theKeyMustBeTheInstitutionAndTheResource() {
    assertThatThrownBy(() -> CloudEvents.auditEntry(tenant + ":" + UUID.randomUUID(), access("5")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CloudEvents.auditEntry(null, access("5")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aRecordWithoutASequenceOrWithAnotherShapeIsRefused() {
    String key = tenant + ":" + resource;
    assertThatThrownBy(() -> CloudEvents.auditEntry(key, access("")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CloudEvents.auditEntry(key, access("five")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CloudEvents.auditEntry(key, "not json"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CloudEvents.auditEntry(key, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CloudEvents.auditEntry(key, access("5").replace("\"1.0\"", "\"0.3\"")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                CloudEvents.auditEntry(
                    key, access("5").replace("urn:mentora:people-service", "https://x.org")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aTypeThatIsNotAnAuditRecordIsRefusedOnTheAuditTopic() {
    String payload = access("5").replace("EVT-PEO-AccesoDatos", "EVT-PEO-OtraCosa");

    assertThatThrownBy(() -> CloudEvents.auditEntry(tenant + ":" + resource, payload))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aBusinessEventIsReadWhateverItsType() {
    String payload =
        "{\"specversion\":\"1.0\",\"id\":\""
            + eventId
            + "\",\"type\":\"EVT-IDN-UsuarioCreado\",\"source\":\"urn:mentora:identity-service\","
            + "\"tenantid\":\""
            + tenant
            + "\",\"time\":\"2026-12-11T15:00:00Z\",\"actor\":\""
            + actor
            + "\",\"data\":{\"personId\":\"p\",\"accountId\":\"a\"}}";

    BusinessEvent event = CloudEvents.businessEvent(payload);

    assertThat(event.id()).isEqualTo(eventId);
    assertThat(event.type()).isEqualTo("EVT-IDN-UsuarioCreado");
    assertThat(event.source()).isEqualTo("urn:mentora:identity-service");
    assertThat(event.tenantId()).isEqualTo(tenant);
    assertThat(event.actorId()).isEqualTo(actor);
    assertThat(event.data()).containsEntry("personId", "p");
  }

  @Test
  void aBusinessEventWithoutDataOrActorIsStillRead() {
    String payload =
        "{\"specversion\":\"1.0\",\"id\":\""
            + eventId
            + "\",\"type\":\"EVT-IDN-X\",\"source\":\"urn:mentora:identity-service\","
            + "\"tenantid\":\""
            + tenant
            + "\",\"time\":\"2026-12-11T15:00:00Z\"}";

    BusinessEvent event = CloudEvents.businessEvent(payload);

    assertThat(event.data()).isEmpty();
    assertThat(event.actorId()).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"urn:mentora:a", "urn:mentora:people-service", "urn:mentora:a-1-b2"})
  void aSourceOfWordsJoinedByHyphensIsAccepted(String source) {
    assertThat(CloudEvents.businessEvent(from(source)).source()).isEqualTo(source);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "urn:mentora:",
        "urn:mentora:-a",
        "urn:mentora:a-",
        "urn:mentora:a--b",
        "urn:mentora:A",
        "urn:mentora:a_b",
        "urn:other:a"
      })
  void anyOtherSourceIsRefused(String source) {
    assertThatThrownBy(() -> CloudEvents.businessEvent(from(source)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVeryLongSourceDoesNotOverflowTheStack() {
    String source = "urn:mentora:a" + "-a".repeat(100_000);

    assertThat(CloudEvents.businessEvent(from(source)).source()).isEqualTo(source);
  }

  private String from(String source) {
    return "{\"specversion\":\"1.0\",\"id\":\""
        + eventId
        + "\",\"type\":\"EVT-IDN-X\",\"source\":\""
        + source
        + "\",\"tenantid\":\""
        + tenant
        + "\",\"time\":\"2026-12-11T15:00:00Z\"}";
  }

  private String access(String sequence) {
    return envelope(
        "EVT-PEO-AccesoDatosPersonalesRegistrado",
        sequence,
        "\"actorType\":\"USER\",\"actorId\":\""
            + actor
            + "\",\"resourceType\":\"STUDENT\",\"resourceId\":\""
            + resource
            + "\",\"purpose\":\"READ_PROFILE\",\"result\":\"ALLOWED\"");
  }

  private String envelope(String type, String sequence, String data) {
    return "{\"specversion\":\"1.0\",\"id\":\""
        + eventId
        + "\",\"type\":\""
        + type
        + "\",\"source\":\"urn:mentora:people-service\",\"tenantid\":\""
        + tenant
        + "\",\"time\":\"2026-12-11T15:00:00Z\",\"producerseq\":\""
        + sequence
        + "\",\"data\":{"
        + data
        + "}}";
  }
}
