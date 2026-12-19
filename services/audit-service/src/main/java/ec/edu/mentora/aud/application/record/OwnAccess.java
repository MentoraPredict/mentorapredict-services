package ec.edu.mentora.aud.application.record;

import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.domain.record.ActorType;
import ec.edu.mentora.aud.domain.record.AuditEntry;
import ec.edu.mentora.aud.domain.record.RecordKind;
import ec.edu.mentora.aud.domain.record.RecordOrigin;
import ec.edu.mentora.aud.domain.record.RecordResult;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The record of someone using the audit trail. The trail audits itself: the access is stored before
 * its answer is given, and if it cannot be written the operation fails, as any other producer must.
 */
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class OwnAccess {
  private static final String PRODUCER = "audit-service";
  private static final String RESOURCE_TYPE = "AUDIT_LOG";

  private final AuditRecordStore records;
  private final IdGenerator ids;
  private final ClockProvider clock;

  public OwnAccess(AuditRecordStore records, IdGenerator ids, ClockProvider clock) {
    this.records = records;
    this.ids = ids;
    this.clock = clock;
  }

  /** Stores that the caller used the trail of the current institution for that purpose. */
  public void record(UUID callerId, String purpose, Map<String, Object> details) {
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
