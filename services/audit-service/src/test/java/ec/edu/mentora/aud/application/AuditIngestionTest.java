package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.Entries;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase.IngestResult;
import ec.edu.mentora.aud.application.record.AuditIngestion;
import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.application.translation.Translators;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What happens to the entries that arrive. */
class AuditIngestionTest {
  private final UUID tenant = UUID.randomUUID();
  private final Fakes.Records records = new Fakes.Records();
  private final Fakes.Producers producers = new Fakes.Producers("people-service");
  private final Fakes.Alerts alerts = new Fakes.Alerts();
  private final AuditIngestion ingestion =
      new AuditIngestion(
          records,
          producers,
          producers,
          Translators.standard(),
          alerts,
          UUID::randomUUID,
          Fakes.clock());

  @Test
  void anEntryOfARegisteredProducerIsStored() {
    assertThat(ingestion.ingest(Entries.reported(tenant, UUID.randomUUID(), "people-service", 1)))
        .isEqualTo(IngestResult.STORED);
    assertThat(records.entries).hasSize(1);
  }

  @Test
  void theSameEventDeliveredTwiceIsStoredOnce() {
    UUID id = UUID.randomUUID();

    assertThat(ingestion.ingest(Entries.reported(tenant, id, "people-service", 1)))
        .isEqualTo(IngestResult.STORED);
    assertThat(ingestion.ingest(Entries.reported(tenant, id, "people-service", 1)))
        .isEqualTo(IngestResult.DUPLICATE);
    assertThat(records.entries).hasSize(1);
  }

  @Test
  void anEntryOfAnUnregisteredProducerIsRejectedAndCounted() {
    assertThat(ingestion.ingest(Entries.reported(tenant, UUID.randomUUID(), "ghost-service", 1)))
        .isEqualTo(IngestResult.REJECTED);
    assertThat(records.entries).isEmpty();
    assertThat(producers.rejected).singleElement().asString().startsWith("ghost-service");
  }

  @Test
  void theEntryIsStoredInTheChainOfItsOwnInstitution() {
    ingestion.ingest(Entries.reported(tenant, UUID.randomUUID(), "people-service", 1));

    assertThat(records.tenantsSeen).containsExactly(tenant);
  }

  @Test
  void aBusinessEventWithATranslatorIsStoredEvenThoughItsServiceIsNotAProducer() {
    UUID account = UUID.randomUUID();
    BusinessEvent event =
        new BusinessEvent(
            UUID.randomUUID(),
            "EVT-IDN-UsuarioCreado",
            "urn:mentora:identity-service",
            tenant,
            Entries.AT,
            null,
            Map.of("personId", UUID.randomUUID().toString(), "accountId", account.toString()));

    assertThat(ingestion.ingest(event)).isEqualTo(IngestResult.STORED);
    assertThat(records.entries)
        .singleElement()
        .satisfies(entry -> assertThat(entry.resourceId()).isEqualTo(account));
  }

  @Test
  void aBusinessEventWithoutATranslatorIsIgnored() {
    BusinessEvent event =
        new BusinessEvent(
            UUID.randomUUID(),
            "EVT-IDN-InvitacionSolicitada",
            "urn:mentora:identity-service",
            tenant,
            Entries.AT,
            null,
            Map.of());

    assertThat(ingestion.ingest(event)).isEqualTo(IngestResult.IGNORED);
    assertThat(records.entries).isEmpty();
  }

  @Test
  void aMessageThatCannotBeReadIsCounted() {
    ingestion.reject("mp.audit.registro.v1", "The message is not JSON");

    assertThat(producers.rejected).containsExactly("mp.audit.registro.v1: The message is not JSON");
  }

  @Test
  void aSupportAccessRaisesOneAlertForEachPersonAndDay() {
    UUID actor = UUID.randomUUID();

    ingestion.ingest(support(actor));
    ingestion.ingest(support(actor));

    assertThat(alerts.items)
        .singleElement()
        .satisfies(
            alert -> {
              assertThat(alert.type()).isEqualTo(AnomalyType.SUPPORT_ACCESS);
              assertThat(alert.tenantId()).isEqualTo(tenant);
              assertThat(alert.dedupKey()).isEqualTo("support:" + actor + ":2026-12-11");
            });
  }

  private AuditEntry support(UUID actor) {
    AuditEntry base =
        Entries.reported(tenant, UUID.randomUUID(), "people-service", 1, actor, Entries.AT);
    return new AuditEntry(
        base.tenantId(),
        base.id(),
        base.kind(),
        base.origin(),
        base.producer(),
        base.producerSequence(),
        base.actorType(),
        base.actorId(),
        base.resourceType(),
        base.resourceId(),
        base.purpose(),
        base.result(),
        base.occurredAt(),
        base.changes(),
        Map.of("supportAccess", true),
        base.schemaVersion());
  }
}
