package ec.edu.mentora.aud.application.integrity;

import ec.edu.mentora.aud.application.port.in.IntegrityUseCase;
import ec.edu.mentora.aud.application.port.out.AnomalyStore;
import ec.edu.mentora.aud.application.port.out.AuditRecordStore;
import ec.edu.mentora.aud.application.port.out.CheckpointSigner;
import ec.edu.mentora.aud.application.port.out.CheckpointStore;
import ec.edu.mentora.aud.application.port.out.TenantRegistry;
import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification.Reason;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.stereotype.UseCase;
import ec.edu.mentora.platform.tenant.TenantContext;
import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.platform.time.ClockProvider;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Seals the chain with signed checkpoints and checks it. A checkpoint is only signed over a range
 * that verifies: signing a range that is already broken would vouch for it.
 */
@UseCase
@SuppressFBWarnings(
    value = "EI2",
    justification = "The constructor receives collaborators (ports), not values that can leak.")
public final class AuditIntegrity implements IntegrityUseCase {
  private final AuditRecordStore records;
  private final CheckpointStore checkpoints;
  private final CheckpointSigner signer;
  private final AnomalyStore alerts;
  private final TenantRegistry tenants;
  private final IdGenerator ids;
  private final ClockProvider clock;

  @SuppressWarnings("checkstyle:ParameterNumber") // Wiring of collaborators, not data.
  public AuditIntegrity(
      AuditRecordStore records,
      CheckpointStore checkpoints,
      CheckpointSigner signer,
      AnomalyStore alerts,
      TenantRegistry tenants,
      IdGenerator ids,
      ClockProvider clock) {
    this.records = records;
    this.checkpoints = checkpoints;
    this.signer = signer;
    this.alerts = alerts;
    this.tenants = tenants;
    this.ids = ids;
    this.clock = clock;
  }

  @Override
  public int sealAll() {
    int sealed = 0;
    for (UUID tenant : tenants.tenants()) {
      if (TenantScope.enTenant(tenant, this::seal).isPresent()) {
        sealed++;
      }
    }
    return sealed;
  }

  @Override
  public int verifyAll() {
    int failures = 0;
    for (UUID tenant : tenants.tenants()) {
      IntegrityVerification result = TenantScope.enTenant(tenant, () -> verify(null));
      if (!result.intact()) {
        failures++;
        TenantScope.enTenant(tenant, () -> raise(result));
      }
    }
    return failures;
  }

  @Override
  public IntegrityVerification verify(@Nullable Long fromRecordNumber) {
    long last = records.lastNumber();
    long start = fromRecordNumber == null ? 1 : fromRecordNumber;
    if (start < 1) {
      throw new IllegalArgumentException("The first record to check is 1 or later");
    }
    Optional<ChainBreak> recordBreak = records.firstBreak(start);
    CheckpointCheck checkpointCheck = checkCheckpoints();
    if (recordBreak.isPresent()) {
      ChainBreak broken = recordBreak.get();
      return new IntegrityVerification(
          false,
          start,
          last,
          checkpointCheck.checked(),
          broken.number(),
          checkpointCheck.brokenNumber(),
          broken.reason());
    }
    if (checkpointCheck.reason() != null) {
      return new IntegrityVerification(
          false,
          start,
          last,
          checkpointCheck.checked(),
          null,
          checkpointCheck.brokenNumber(),
          checkpointCheck.reason());
    }
    return new IntegrityVerification(
        true, start, last, checkpointCheck.checked(), null, null, null);
  }

  @Override
  public Page<IntegrityCheckpoint> list(int limit, @Nullable String cursor) {
    return checkpoints.list(limit, cursor);
  }

  /** Seals what was stored since the last checkpoint, if there is anything and it verifies. */
  private Optional<IntegrityCheckpoint> seal() {
    UUID tenant = TenantContext.require();
    long last = records.lastNumber();
    Optional<IntegrityCheckpoint> previous = checkpoints.last();
    long from = previous.map(checkpoint -> checkpoint.toRecordNumber() + 1).orElse(1L);
    if (last < from) {
      return Optional.empty();
    }
    Optional<ChainBreak> broken = records.firstBreak(from);
    if (broken.isPresent()) {
      raise(
          new IntegrityVerification(
              false, from, last, 0, broken.get().number(), null, broken.get().reason()));
      return Optional.empty();
    }
    String recordsHash =
        records
            .hashOf(last)
            .orElseThrow(() -> new IllegalStateException("The last record has no hash"));
    long number = previous.map(checkpoint -> checkpoint.number() + 1).orElse(1L);
    String previousHash =
        previous.map(checkpoint -> checkpoint.hash(tenant)).orElse(IntegrityCheckpoint.ZERO_HASH);
    // The database keeps microseconds, so the signed text must not carry more.
    Instant signedAt = clock.clock().instant().truncatedTo(ChronoUnit.MICROS);
    IntegrityCheckpoint unsigned =
        new IntegrityCheckpoint(
            ids.newId(), number, from, last, recordsHash, previousHash, signedAt, "", "");
    IntegrityCheckpoint checkpoint =
        unsigned.signedWith(signer.keyId(), signer.sign(unsigned.signedContent(tenant)));
    checkpoints.append(checkpoint);
    return Optional.of(checkpoint);
  }

  private boolean raise(IntegrityVerification result) {
    UUID tenant = TenantContext.require();
    Long record = result.firstBrokenRecordNumber();
    Long checkpoint = result.firstBrokenCheckpointNumber();
    Reason reason = result.reason() == null ? Reason.CHECKPOINT_MISMATCH : result.reason();
    String where = record != null ? "record:" + record : "checkpoint:" + checkpoint;
    return alerts.add(
        new AnomalyAlert(
            ids.newId(),
            tenant,
            AnomalyType.INTEGRITY_FAILURE,
            clock.clock().instant(),
            null,
            null,
            "integrity:" + where + ":" + reason,
            Map.of(
                "reason",
                reason.name(),
                "firstBrokenRecordNumber",
                record == null ? Long.valueOf(-1L) : record,
                "firstBrokenCheckpointNumber",
                checkpoint == null ? Long.valueOf(-1L) : checkpoint)));
  }

  private CheckpointCheck checkCheckpoints() {
    UUID tenant = TenantContext.require();
    List<IntegrityCheckpoint> all = checkpoints.all();
    String expectedPrevious = IntegrityCheckpoint.ZERO_HASH;
    long expectedNumber = 1;
    int checked = 0;
    for (IntegrityCheckpoint checkpoint : all) {
      checked++;
      if (checkpoint.number() != expectedNumber
          || !checkpoint.previousCheckpointHash().equals(expectedPrevious)) {
        return new CheckpointCheck(checked, checkpoint.number(), Reason.CHECKPOINT_CHAIN_BROKEN);
      }
      boolean signed =
          signer.verify(
              checkpoint.keyId(), checkpoint.signedContent(tenant), checkpoint.signature());
      if (!signed) {
        return new CheckpointCheck(
            checked, checkpoint.number(), Reason.CHECKPOINT_SIGNATURE_INVALID);
      }
      Optional<String> coveredHash = records.hashOf(checkpoint.toRecordNumber());
      if (coveredHash.isEmpty()) {
        return new CheckpointCheck(checked, checkpoint.number(), Reason.MISSING_RECORD);
      }
      if (!coveredHash.get().equals(checkpoint.recordsHash())) {
        return new CheckpointCheck(checked, checkpoint.number(), Reason.CHECKPOINT_MISMATCH);
      }
      expectedPrevious = checkpoint.hash(tenant);
      expectedNumber++;
    }
    return new CheckpointCheck(checked, null, null);
  }

  /** What checking the checkpoints found. */
  private record CheckpointCheck(
      int checked, @Nullable Long brokenNumber, @Nullable Reason reason) {}
}
