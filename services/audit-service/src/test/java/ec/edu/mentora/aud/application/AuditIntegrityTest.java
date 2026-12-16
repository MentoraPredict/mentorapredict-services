package ec.edu.mentora.aud.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.aud.Entries;
import ec.edu.mentora.aud.application.integrity.AuditIntegrity;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import ec.edu.mentora.aud.domain.integrity.ChainBreak;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification.Reason;
import ec.edu.mentora.platform.tenant.TenantScope;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** The checkpoints that seal the chain and the verification that checks it. */
class AuditIntegrityTest {
  private final UUID tenant = UUID.randomUUID();
  private final Fakes.Records records = new Fakes.Records();
  private final Fakes.Checkpoints checkpoints = new Fakes.Checkpoints();
  private final Fakes.Alerts alerts = new Fakes.Alerts();
  private final AuditIntegrity integrity =
      new AuditIntegrity(
          records,
          checkpoints,
          new Fakes.Signer(),
          alerts,
          new Fakes.Tenants(tenant),
          UUID::randomUUID,
          Fakes.clock());

  @Test
  void theFirstCheckpointCoversEverythingAndTheNextOnesLinkToThePreviousOne() {
    addRecords(5);
    assertThat(integrity.sealAll()).isEqualTo(1);
    addRecords(3);
    assertThat(integrity.sealAll()).isEqualTo(1);

    IntegrityCheckpoint first = checkpoints.items.get(0);
    IntegrityCheckpoint second = checkpoints.items.get(1);
    assertThat(first.number()).isEqualTo(1);
    assertThat(first.fromRecordNumber()).isEqualTo(1);
    assertThat(first.toRecordNumber()).isEqualTo(5);
    assertThat(first.previousCheckpointHash()).isEqualTo(IntegrityCheckpoint.ZERO_HASH);
    assertThat(first.recordsHash()).isEqualTo(Fakes.Records.hashFor(5));
    assertThat(second.number()).isEqualTo(2);
    assertThat(second.fromRecordNumber()).isEqualTo(6);
    assertThat(second.toRecordNumber()).isEqualTo(8);
    assertThat(second.previousCheckpointHash()).isEqualTo(first.hash(tenant));
    assertThat(second.keyId()).isEqualTo("test-key");
  }

  @Test
  void nothingIsSealedWhenNothingIsNew() {
    addRecords(2);
    integrity.sealAll();

    assertThat(integrity.sealAll()).isZero();
    assertThat(checkpoints.items).hasSize(1);
  }

  @Test
  void aRangeThatDoesNotVerifyIsNotSealedAndRaisesAnAlert() {
    addRecords(4);
    records.broken = new ChainBreak(3, Reason.RECORD_HASH_MISMATCH);

    assertThat(integrity.sealAll()).isZero();
    assertThat(checkpoints.items).isEmpty();
    assertThat(alerts.items)
        .singleElement()
        .satisfies(
            alert -> {
              assertThat(alert.type()).isEqualTo(AnomalyType.INTEGRITY_FAILURE);
              assertThat(alert.details()).containsEntry("firstBrokenRecordNumber", 3L);
              assertThat(alert.details()).containsEntry("reason", "RECORD_HASH_MISMATCH");
            });
  }

  @Test
  void aCleanChainWithItsCheckpointsVerifies() {
    addRecords(5);
    integrity.sealAll();

    IntegrityVerification result = verify(null);

    assertThat(result.intact()).isTrue();
    assertThat(result.checkedFrom()).isEqualTo(1);
    assertThat(result.checkedTo()).isEqualTo(5);
    assertThat(result.checkpointsChecked()).isEqualTo(1);
    assertThat(result.reason()).isNull();
  }

  @Test
  void aBrokenRecordIsReportedWithItsNumber() {
    addRecords(5);
    records.broken = new ChainBreak(4, Reason.CHAIN_LINK_BROKEN);

    IntegrityVerification result = verify(null);

    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenRecordNumber()).isEqualTo(4);
    assertThat(result.reason()).isEqualTo(Reason.CHAIN_LINK_BROKEN);
  }

  @Test
  void aCheckpointWhoseSignatureWasChangedIsDetected() {
    addRecords(5);
    integrity.sealAll();
    IntegrityCheckpoint original = checkpoints.items.get(0);
    checkpoints.items.set(0, withSignature(original, "sig:forged"));

    IntegrityVerification result = verify(null);

    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenCheckpointNumber()).isEqualTo(1);
    assertThat(result.reason()).isEqualTo(Reason.CHECKPOINT_SIGNATURE_INVALID);
  }

  @Test
  void aCheckpointSignedByAnUnknownKeyIsDetected() {
    addRecords(5);
    integrity.sealAll();
    IntegrityCheckpoint original = checkpoints.items.get(0);
    checkpoints.items.set(
        0,
        new IntegrityCheckpoint(
            original.id(),
            original.number(),
            original.fromRecordNumber(),
            original.toRecordNumber(),
            original.recordsHash(),
            original.previousCheckpointHash(),
            original.signedAt(),
            "other-key",
            original.signature()));

    assertThat(verify(null).reason()).isEqualTo(Reason.CHECKPOINT_SIGNATURE_INVALID);
  }

  @Test
  void aRecordChangedAfterItWasSealedIsDetectedByTheCheckpoint() {
    addRecords(5);
    integrity.sealAll();
    records.alteredHashes.add(5L);

    IntegrityVerification result = verify(null);

    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenCheckpointNumber()).isEqualTo(1);
    assertThat(result.reason()).isEqualTo(Reason.CHECKPOINT_MISMATCH);
  }

  @Test
  void aRemovedCheckpointBreaksTheChainOfCheckpoints() {
    addRecords(5);
    integrity.sealAll();
    addRecords(3);
    integrity.sealAll();
    checkpoints.items.remove(0);

    IntegrityVerification result = verify(null);

    assertThat(result.intact()).isFalse();
    assertThat(result.firstBrokenCheckpointNumber()).isEqualTo(2);
    assertThat(result.reason()).isEqualTo(Reason.CHECKPOINT_CHAIN_BROKEN);
  }

  @Test
  void aSealedRecordThatNoLongerExistsIsDetected() {
    addRecords(5);
    integrity.sealAll();
    records.entries.subList(3, 5).clear();

    assertThat(verify(null).reason()).isEqualTo(Reason.MISSING_RECORD);
  }

  @Test
  void theScheduledVerificationRaisesOneAlertPerFailureAndNoRepeats() {
    addRecords(5);
    records.broken = new ChainBreak(2, Reason.RECORD_HASH_MISMATCH);

    assertThat(integrity.verifyAll()).isEqualTo(1);
    assertThat(integrity.verifyAll()).isEqualTo(1);

    assertThat(alerts.items).hasSize(1);
  }

  @Test
  void theFirstRecordToCheckCannotBeBelowOne() {
    assertThatThrownBy(() -> verify(0L)).isInstanceOf(IllegalArgumentException.class);
  }

  private void addRecords(int count) {
    for (int i = 0; i < count; i++) {
      records.ids.add(UUID.randomUUID());
      records.entries.add(Entries.reported(tenant, UUID.randomUUID(), "people-service", i + 1L));
    }
  }

  private IntegrityVerification verify(@Nullable Long from) {
    return TenantScope.enTenant(tenant, () -> integrity.verify(from));
  }

  private static IntegrityCheckpoint withSignature(IntegrityCheckpoint original, String signature) {
    return new IntegrityCheckpoint(
        original.id(),
        original.number(),
        original.fromRecordNumber(),
        original.toRecordNumber(),
        original.recordsHash(),
        original.previousCheckpointHash(),
        original.signedAt(),
        original.keyId(),
        signature);
  }
}
