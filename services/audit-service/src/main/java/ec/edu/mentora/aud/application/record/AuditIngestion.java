package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.port.out.AcceptedProducers;
import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.RejectionLog;
import ec.edu.mentora.aud.application.translation.AuditTranslator;
import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.application.translation.Translators;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Takes entries into the chain. The id of the event is what recognises a repeated delivery, and the
 * database decides it in the same statement that stores the entry, so no second step can fail
 * between "seen" and "stored". An access made to give support also raises an alert, so the
 * institution learns of it without having to look for it.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AuditIngestion implements IngestionUseCase {
  private final AuditRecordStore records;
  private final AcceptedProducers producers;
  private final RejectionLog rejections;
  private final Translators translators;
  private final AnomalyStore alerts;
  private final IdGenerator ids;
  private final ClockProvider clock;

  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  public AuditIngestion(
      AuditRecordStore records,
      AcceptedProducers producers,
      RejectionLog rejections,
      Translators translators,
      AnomalyStore alerts,
      IdGenerator ids,
      ClockProvider clock) {
    this.records = records;
    this.producers = producers;
    this.rejections = rejections;
    this.translators = translators;
    this.alerts = alerts;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public IngestResult ingest(AuditEntry entry) {
    if (entry.origin() == RecordOrigin.REPORTED && !producers.accepts(entry.producer())) {
      rejections.add(entry.producer(), "The producer is not registered");
      return IngestResult.REJECTED;
    }
    boolean stored =
        TenantScope.enTenant(
            entry.tenantId(),
            () -> {
              boolean added = records.append(entry);
              // Also on a repeated delivery: the first one may have stopped before the alert.
              announceSupport(entry);
              return added;
            });
    return stored ? IngestResult.STORED : IngestResult.DUPLICATE;
  }

  @Override
  public IngestResult ingest(BusinessEvent event) {
    Optional<AuditTranslator> translator = translators.forType(event.type());
    if (translator.isEmpty()) {
      return IngestResult.IGNORED;
    }
    return ingest(translator.get().translate(event));
  }

  /** One alert for each person of support and day. */
  private void announceSupport(AuditEntry entry) {
    UUID actor = entry.actorId();
    if (actor == null || !Boolean.TRUE.equals(entry.details().get("supportAccess"))) {
      return;
    }
    Instant now = clock.clock().instant();
    String day = entry.occurredAt().atZone(ZoneOffset.UTC).toLocalDate().toString();
    alerts.add(
        new AnomalyAlert(
            ids.newId(),
            entry.tenantId(),
            AnomalyType.SUPPORT_ACCESS,
            now,
            actor,
            entry.producer(),
            "support:" + actor + ":" + day,
            Map.of("resourceType", entry.resourceType(), "purpose", entry.purpose())));
  }

  @Override
  public void reject(String source, String reason) {
    rejections.add(source, reason);
  }
}
