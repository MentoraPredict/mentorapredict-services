package ec.edu.mentora.aud.interfaces.rest;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.breach.Breach;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.FieldChange;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * Domain to API. The generated models share their names with the domain, so they are written in
 * full here and nowhere else.
 */
final class RestMappers {
  private RestMappers() {}

  static ec.edu.mentora.aud.interfaces.rest.model.AuditRecordPage records(Page<AuditRecord> page) {
    return new ec.edu.mentora.aud.interfaces.rest.model.AuditRecordPage(
            page.items().stream().map(RestMappers::record).toList())
        .nextCursor(page.nextCursor());
  }

  static ec.edu.mentora.aud.interfaces.rest.model.AuditRecord record(AuditRecord record) {
    AuditEntry entry = record.entry();
    List<ec.edu.mentora.aud.interfaces.rest.model.FieldChange> changes =
        entry.changes().stream().map(RestMappers::change).toList();
    return new ec.edu.mentora.aud.interfaces.rest.model.AuditRecord()
        .id(entry.id())
        .number(record.number())
        .kind(ec.edu.mentora.aud.interfaces.rest.model.RecordKind.valueOf(entry.kind().name()))
        .origin(
            ec.edu.mentora.aud.interfaces.rest.model.RecordOrigin.valueOf(entry.origin().name()))
        .producer(entry.producer())
        .producerSequence(entry.producerSequence())
        .actorType(
            ec.edu.mentora.aud.interfaces.rest.model.ActorType.valueOf(entry.actorType().name()))
        .actorId(entry.actorId())
        .resourceType(entry.resourceType())
        .resourceId(entry.resourceId())
        .purpose(entry.purpose())
        .result(
            ec.edu.mentora.aud.interfaces.rest.model.RecordResult.valueOf(entry.result().name()))
        .occurredAt(utc(entry.occurredAt()))
        .recordedAt(utc(record.recordedAt()))
        .changes(changes.isEmpty() ? null : changes)
        .details(entry.details())
        .schemaVersion(entry.schemaVersion())
        .previousHash(record.previousHash())
        .hash(record.hash());
  }

  private static ec.edu.mentora.aud.interfaces.rest.model.FieldChange change(FieldChange change) {
    return new ec.edu.mentora.aud.interfaces.rest.model.FieldChange(change.field())
        .beforeFingerprint(change.beforeFingerprint())
        .afterFingerprint(change.afterFingerprint())
        .before(change.before())
        .after(change.after());
  }

  static ec.edu.mentora.aud.interfaces.rest.model.IntegrityCheckpointPage checkpoints(
      Page<IntegrityCheckpoint> page) {
    return new ec.edu.mentora.aud.interfaces.rest.model.IntegrityCheckpointPage(
            page.items().stream().map(RestMappers::checkpoint).toList())
        .nextCursor(page.nextCursor());
  }

  private static ec.edu.mentora.aud.interfaces.rest.model.IntegrityCheckpoint checkpoint(
      IntegrityCheckpoint checkpoint) {
    return new ec.edu.mentora.aud.interfaces.rest.model.IntegrityCheckpoint()
        .id(checkpoint.id())
        .number(checkpoint.number())
        .fromRecordNumber(checkpoint.fromRecordNumber())
        .toRecordNumber(checkpoint.toRecordNumber())
        .recordsHash(checkpoint.recordsHash())
        .previousCheckpointHash(checkpoint.previousCheckpointHash())
        .signedAt(utc(checkpoint.signedAt()))
        .keyId(checkpoint.keyId())
        .signature(checkpoint.signature());
  }

  static ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerification verification(
      IntegrityVerification result) {
    ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerification model =
        new ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerification(
            result.intact(), result.checkedFrom(), result.checkedTo(), result.checkpointsChecked());
    model.setFirstBrokenRecordNumber(result.firstBrokenRecordNumber());
    model.setFirstBrokenCheckpointNumber(result.firstBrokenCheckpointNumber());
    if (result.reason() != null) {
      model.setReason(
          ec.edu.mentora.aud.interfaces.rest.model.IntegrityVerification.ReasonEnum.valueOf(
              result.reason().name()));
    }
    return model;
  }

  static ec.edu.mentora.aud.interfaces.rest.model.AnomalyAlertPage alerts(Page<AnomalyAlert> page) {
    return new ec.edu.mentora.aud.interfaces.rest.model.AnomalyAlertPage(
            page.items().stream().map(RestMappers::alert).toList())
        .nextCursor(page.nextCursor());
  }

  private static ec.edu.mentora.aud.interfaces.rest.model.AnomalyAlert alert(AnomalyAlert alert) {
    return new ec.edu.mentora.aud.interfaces.rest.model.AnomalyAlert()
        .id(alert.id())
        .type(ec.edu.mentora.aud.interfaces.rest.model.AnomalyType.valueOf(alert.type().name()))
        .detectedAt(utc(alert.detectedAt()))
        .actorId(alert.actorId())
        .producer(alert.producer())
        .details(alert.details());
  }

  static ec.edu.mentora.aud.interfaces.rest.model.AccessReportPage accesses(
      Page<ResourceAccess> page) {
    return new ec.edu.mentora.aud.interfaces.rest.model.AccessReportPage(
            page.items().stream().map(RestMappers::access).toList())
        .nextCursor(page.nextCursor());
  }

  private static ec.edu.mentora.aud.interfaces.rest.model.ResourceAccess access(
      ResourceAccess access) {
    return new ec.edu.mentora.aud.interfaces.rest.model.ResourceAccess(
        utc(access.occurredAt()),
        access.roles(),
        access.purpose(),
        ec.edu.mentora.aud.interfaces.rest.model.RecordResult.valueOf(access.result().name()));
  }

  static ec.edu.mentora.aud.interfaces.rest.model.BreachPage breaches(Page<Breach> page) {
    return new ec.edu.mentora.aud.interfaces.rest.model.BreachPage(
            page.items().stream().map(RestMappers::breach).toList())
        .nextCursor(page.nextCursor());
  }

  static ec.edu.mentora.aud.interfaces.rest.model.BreachReport report(BreachReport report) {
    return new ec.edu.mentora.aud.interfaces.rest.model.BreachReport(
        breach(report.breach()),
        report.affected().stream()
            .map(
                resource ->
                    new ec.edu.mentora.aud.interfaces.rest.model.AffectedResource(
                        resource.resourceType(), resource.resourceId()))
            .toList());
  }

  private static ec.edu.mentora.aud.interfaces.rest.model.Breach breach(Breach breach) {
    return new ec.edu.mentora.aud.interfaces.rest.model.Breach()
        .id(breach.id())
        .registeredAt(utc(breach.registeredAt()))
        .registeredBy(breach.registeredBy())
        .knownAt(utc(breach.knownAt()))
        .noticeDeadline(utc(breach.noticeDeadline()))
        .summary(breach.summary())
        .from(utc(breach.from()))
        .to(utc(breach.to()))
        .actorId(breach.actorId())
        .resourceType(breach.resourceType());
  }

  private static OffsetDateTime utc(Instant instant) {
    return instant.atOffset(ZoneOffset.UTC);
  }
}
