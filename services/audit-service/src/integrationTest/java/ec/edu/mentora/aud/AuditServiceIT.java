package ec.edu.mentora.aud;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.aud.application.port.in.AnomalyUseCase;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.port.in.IngestionUseCase.IngestResult;
import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification.Reason;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

/**
 * The whole service on real PostgreSQL: ingestion, queries, checkpoints, tampering and alerts. The
 * dev profile gives the checkpoints a key that lasts as long as the process.
 */
@SpringBootTest
@ActiveProfiles("dev")
@ContextConfiguration(initializers = AuditPostgresInitializer.class)
@TestPropertySource(
    properties = {
      "mentora.audit.anomalies.gap-grace=1ms",
      "mentora.audit.anomalies.min-access-count=5"
    })
class AuditServiceIT {
  private static final RecordFilter FROM_PEOPLE =
      new RecordFilter(null, null, null, null, "people-service", null, null);

  @Autowired private IngestionUseCase ingestion;
  @Autowired private QueryRecordsUseCase queries;
  @Autowired private IntegrityUseCase integrity;
  @Autowired private AnomalyUseCase anomalies;
  @Autowired private JdbcTemplate jdbc;

  private final UUID tenant = UUID.randomUUID();
  private final UUID caller = UUID.randomUUID();

  @Test
  void recordsAreStoredOnceAndListedNewestFirstByCursor() {
    UUID repeated = UUID.randomUUID();
    ingest(tenant, repeated, 1);
    assertThat(ingest(tenant, repeated, 1)).isEqualTo(IngestResult.DUPLICATE);
    for (int sequence = 2; sequence <= 5; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }

    Page<AuditRecord> first = as(tenant, () -> queries.list(caller, FROM_PEOPLE, 2, null));
    assertThat(first.items()).extracting(AuditRecord::number).containsExactly(5L, 4L);
    assertThat(first.nextCursor()).isNotNull();
    Page<AuditRecord> second =
        as(tenant, () -> queries.list(caller, FROM_PEOPLE, 2, first.nextCursor()));
    assertThat(second.items()).extracting(AuditRecord::number).containsExactly(3L, 2L);
    Page<AuditRecord> last =
        as(tenant, () -> queries.list(caller, FROM_PEOPLE, 2, second.nextCursor()));
    assertThat(last.items()).extracting(AuditRecord::number).containsExactly(1L);
    assertThat(last.nextCursor()).isNull();
    assertThat(last.items().getFirst().previousHash()).isEqualTo("0".repeat(64));
    // Record 4 is the second of the first page, and it follows record 3, the first of the second.
    assertThat(first.items().get(1).previousHash()).isEqualTo(second.items().getFirst().hash());
  }

  @Test
  void filtersNarrowTheResult() {
    UUID actor = UUID.randomUUID();
    ingestion.ingest(
        Entries.reported(tenant, UUID.randomUUID(), "people-service", 1, actor, Instant.now()));
    ingest(tenant, UUID.randomUUID(), 2);

    Page<AuditRecord> byActor =
        as(
            tenant,
            () ->
                queries.list(
                    caller,
                    new RecordFilter(actor, null, null, RecordKind.ACCESS, null, null, null),
                    50,
                    null));
    Page<AuditRecord> future =
        as(
            tenant,
            () ->
                queries.list(
                    caller,
                    new RecordFilter(
                        null,
                        null,
                        null,
                        null,
                        "people-service",
                        Instant.now().plusSeconds(60),
                        null),
                    50,
                    null));

    assertThat(byActor.items())
        .singleElement()
        .satisfies(record -> assertThat(record.entry().actorId()).isEqualTo(actor));
    assertThat(future.items()).isEmpty();
  }

  @Test
  void anInstitutionNeverSeesTheRecordsOfAnother() {
    UUID other = UUID.randomUUID();
    UUID mine = UUID.randomUUID();
    UUID theirs = UUID.randomUUID();
    ingest(tenant, mine, 1);
    ingest(other, theirs, 1);

    Page<AuditRecord> seen = as(tenant, () -> queries.list(caller, FROM_PEOPLE, 50, null));

    assertThat(seen.items()).extracting(record -> record.entry().id()).containsExactly(mine);
    assertThat(as(tenant, () -> queries.read(caller, theirs))).isEmpty();
    assertThat(as(other, () -> queries.read(caller, theirs))).isPresent();
  }

  @Test
  void everyQueryIsRecordedAsAnAccessByTheCaller() {
    as(tenant, () -> queries.list(caller, RecordFilter.none(), 50, null));

    Page<AuditRecord> audited =
        as(
            tenant,
            () ->
                queries.list(
                    caller,
                    new RecordFilter(
                        caller, "AUDIT_LOG", null, RecordKind.ACCESS, "audit-service", null, null),
                    50,
                    null));

    assertThat(audited.items()).isNotEmpty();
    assertThat(audited.items().getLast().entry().purpose()).isEqualTo("AUDIT_QUERY");
  }

  @Test
  void checkpointsSealTheChainAndLinkToEachOther() {
    for (int sequence = 1; sequence <= 3; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    integrity.sealAll();
    for (int sequence = 4; sequence <= 5; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    integrity.sealAll();

    List<IntegrityCheckpoint> newestFirst = as(tenant, () -> integrity.list(10, null)).items();

    assertThat(newestFirst).hasSize(2);
    assertThat(newestFirst.get(1).fromRecordNumber()).isEqualTo(1);
    assertThat(newestFirst.get(1).toRecordNumber()).isEqualTo(3);
    assertThat(newestFirst.get(0).fromRecordNumber()).isEqualTo(4);
    assertThat(newestFirst.get(0).toRecordNumber()).isEqualTo(5);
    assertThat(newestFirst.get(0).previousCheckpointHash())
        .isEqualTo(newestFirst.get(1).hash(tenant));
    assertThat(as(tenant, () -> integrity.verify(null)).intact()).isTrue();
  }

  @Test
  void anAlteredRecordIsFoundByTheVerification() throws SQLException {
    for (int sequence = 1; sequence <= 3; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    integrity.sealAll();
    assertThat(as(tenant, () -> integrity.verify(null)).intact()).isTrue();

    asOwner(tenant, "update aud.audit_record set purpose = 'TAMPERED' where number = 2");

    IntegrityVerification result = as(tenant, () -> integrity.verify(null));
    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenRecordNumber()).isEqualTo(2L);
    assertThat(result.reason()).isEqualTo(Reason.RECORD_HASH_MISMATCH);
  }

  @Test
  void aBrokenRangeIsNotSealedAndRaisesOneAlert() throws SQLException {
    for (int sequence = 1; sequence <= 3; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    asOwner(tenant, "update aud.audit_record set purpose = 'TAMPERED' where number = 2");

    integrity.sealAll();
    integrity.verifyAll();

    assertThat(as(tenant, () -> integrity.list(10, null)).items()).isEmpty();
    Page<AnomalyAlert> alerts =
        as(tenant, () -> anomalies.list(AnomalyType.INTEGRITY_FAILURE, 10, null));
    assertThat(alerts.items()).hasSize(1);
    assertThat(alerts.items().getFirst().details()).containsEntry("firstBrokenRecordNumber", 2);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from aud.alert_outbox where tenant_id = ?", Long.class, tenant))
        .isEqualTo(1L);
  }

  @Test
  void aRemovedRecordIsFound() throws SQLException {
    for (int sequence = 1; sequence <= 4; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    integrity.sealAll();

    asOwner(tenant, "delete from aud.audit_record where number = 2");

    IntegrityVerification result = as(tenant, () -> integrity.verify(null));
    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenRecordNumber()).isEqualTo(3L);
    assertThat(result.reason()).isEqualTo(Reason.MISSING_RECORD);
  }

  @Test
  void aRemovedLastRecordIsFoundByTheCheckpointThatCoveredIt() throws SQLException {
    for (int sequence = 1; sequence <= 4; sequence++) {
      ingest(tenant, UUID.randomUUID(), sequence);
    }
    integrity.sealAll();

    asOwner(tenant, "delete from aud.audit_record where number = 4");

    IntegrityVerification result = as(tenant, () -> integrity.verify(null));
    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenCheckpointNumber()).isEqualTo(1L);
    assertThat(result.reason()).isEqualTo(Reason.MISSING_RECORD);
  }

  @Test
  void aGapInTheSequenceOfAProducerRaisesOneAlert() throws InterruptedException {
    ingest(tenant, UUID.randomUUID(), 1);
    ingest(tenant, UUID.randomUUID(), 2);
    ingest(tenant, UUID.randomUUID(), 5);
    Thread.sleep(50);

    anomalies.detectAll();
    anomalies.detectAll();

    List<AnomalyAlert> alerts =
        as(tenant, () -> anomalies.list(AnomalyType.SEQUENCE_GAP, 10, null)).items();
    assertThat(alerts).hasSize(1);
    assertThat(alerts.getFirst().producer()).isEqualTo("people-service");
    assertThat(alerts.getFirst().details()).containsEntry("fromSequence", 3);
    assertThat(alerts.getFirst().details()).containsEntry("toSequence", 4);
  }

  @Test
  void anActorWhoReadsFarMoreThanUsualRaisesAnAlert() {
    UUID busy = UUID.randomUUID();
    for (int sequence = 1; sequence <= 8; sequence++) {
      ingestion.ingest(
          Entries.reported(
              tenant, UUID.randomUUID(), "people-service", sequence, busy, Instant.now()));
    }

    anomalies.detectAll();

    List<AnomalyAlert> alerts =
        as(tenant, () -> anomalies.list(AnomalyType.UNUSUAL_ACCESS_VOLUME, 10, null)).items();
    assertThat(alerts).hasSize(1);
    assertThat(alerts.getFirst().actorId()).isEqualTo(busy);
  }

  @Test
  void aMessageThatCannotBeReadIsCountedWithoutItsContent() {
    String reason = "Unreadable " + UUID.randomUUID();

    ingestion.reject("mp.audit.registro.v1", reason);

    assertThat(
            jdbc.queryForObject(
                "select count(*) from aud.rejected_message where reason = ?", Long.class, reason))
        .isEqualTo(1L);
  }

  private IngestResult ingest(UUID institution, UUID eventId, long sequence) {
    return ingestion.ingest(Entries.reported(institution, eventId, "people-service", sequence));
  }

  private static <T> T as(UUID institution, Supplier<T> work) {
    return TenantScope.enTenant(institution, work);
  }

  /** Changes the table as its owner would, with the protection trigger off. */
  private void asOwner(UUID institution, String sql) throws SQLException {
    try (Connection connection = AuditDatabase.owner(institution);
        Statement statement = connection.createStatement()) {
      statement.execute("alter table aud.audit_record disable trigger refuse_update_delete");
      try {
        assertThat(statement.executeUpdate(sql)).isEqualTo(1);
      } finally {
        statement.execute("alter table aud.audit_record enable trigger refuse_update_delete");
      }
    }
  }
}
