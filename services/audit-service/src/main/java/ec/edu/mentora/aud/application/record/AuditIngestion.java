package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.in.IngestionUseCase;
import ec.edu.mentora.aud.application.port.out.AcceptedProducers;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.RejectionLog;
import ec.edu.mentora.aud.application.translation.AuditTranslator;
import ec.edu.mentora.aud.application.translation.BusinessEvent;
import ec.edu.mentora.aud.application.translation.Translators;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantScope;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;

/**
 * Takes entries into the chain. The id of the event is what recognises a repeated delivery, and the
 * database decides it in the same statement that stores the entry, so no second step can fail
 * between "seen" and "stored".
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

  public AuditIngestion(
      AuditRecordStore records,
      AcceptedProducers producers,
      RejectionLog rejections,
      Translators translators) {
    this.records = records;
    this.producers = producers;
    this.rejections = rejections;
    this.translators = translators;
  }

  @Override
  public IngestResult ingest(AuditEntry entry) {
    if (entry.origin() == RecordOrigin.REPORTED && !producers.accepts(entry.producer())) {
      rejections.add(entry.producer(), "The producer is not registered");
      return IngestResult.REJECTED;
    }
    boolean stored = TenantScope.enTenant(entry.tenantId(), () -> records.append(entry));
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

  @Override
  public void reject(String source, String reason) {
    rejections.add(source, reason);
  }
}
