package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.in.QueryRecordsUseCase;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.record.AuditRecord;
import ec.edu.mentora.aud.domain.record.RecordFilter;
import ec.edu.mentora.aud.domain.report.ResourceAccess;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reads the records. Every query is recorded before its answer is given (see {@link OwnAccess}).
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AuditQueries implements QueryRecordsUseCase {
  private final AuditRecordStore records;
  private final OwnAccess ownAccess;

  public AuditQueries(AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    this.records = records;
    this.ownAccess = new OwnAccess(records, ids, clock);
  }

  @Override
  public Page<AuditRecord> list(
      UUID callerId, RecordFilter filter, int limit, @Nullable String cursor) {
    ownAccess.record(callerId, "AUDIT_QUERY", Map.of("limit", limit, "paged", cursor != null));
    return records.list(filter, limit, cursor);
  }

  @Override
  public Optional<AuditRecord> read(UUID callerId, UUID recordId) {
    ownAccess.record(callerId, "AUDIT_RECORD_READ", Map.of());
    return records.find(recordId);
  }

  @Override
  @SuppressWarnings("checkstyle:ParameterNumber") // The signature comes from the port.
  public Page<ResourceAccess> accessReport(
      UUID callerId, String resourceType, UUID resourceId, int limit, @Nullable String cursor) {
    ownAccess.record(
        callerId,
        "ACCESS_REPORT",
        Map.of("resourceType", resourceType, "resourceId", resourceId.toString()));
    return new AccessReport(records).of(resourceType, resourceId, limit, cursor);
  }
}
