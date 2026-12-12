package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the records. The audit trail audits itself: a query is recorded before its answer is given,
 * and if the record cannot be written the query fails, as any other producer must.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AuditQueries implements QueryRecordsUseCase {
  private static final String PRODUCER = "audit-service";
  private static final String RESOURCE_TYPE = "AUDIT_LOG";

  private final AuditRecordStore records;
  private final IdGenerator ids;
  private final ClockProvider clock;

  public AuditQueries(AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    this.records = records;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public Page<AuditRecord> list(
      UUID callerId, RecordFilter filter, int limit, @Nullable String cursor) {
    recordQuery(callerId, "AUDIT_QUERY", Map.of("limit", limit, "paged", cursor != null));
    return records.list(filter, limit, cursor);
  }

  @Override
  public Optional<AuditRecord> read(UUID callerId, UUID recordId) {
    recordQuery(callerId, "AUDIT_RECORD_READ", Map.of());
    return records.find(recordId);
  }

  private void recordQuery(UUID callerId, String purpose, Map<String, Object> details) {
    UUID tenant = TenantContext.require();
    records.append(
        new AuditEntry(
            tenant,
            ids.newId(),
            RecordKind.ACCESS,
            RecordOrigin.DERIVED,
            PRODUCER,
            null,
            ActorType.USER,
            callerId,
            RESOURCE_TYPE,
            tenant,
            purpose,
            RecordResult.ALLOWED,
            clock.clock().instant(),
            List.of(),
            details,
            1));
  }
}
