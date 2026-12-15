package ec.edu.mentora.aud.domain.integrity;

import org.jspecify.annotations.Nullable;

/**
 * The result of checking the chain and its checkpoints.
 *
 * @param intact whether everything checked is as it was recorded
 * @param checkedFrom the first record checked
 * @param checkedTo the last record checked
 * @param checkpointsChecked how many checkpoints were checked
 * @param firstBrokenRecordNumber the first record that does not match, when a record failed
 * @param firstBrokenCheckpointNumber the first checkpoint that does not match, when one failed
 * @param reason why it failed
 */
public record IntegrityVerification(
    boolean intact,
    long checkedFrom,
    long checkedTo,
    int checkpointsChecked,
    @Nullable Long firstBrokenRecordNumber,
    @Nullable Long firstBrokenCheckpointNumber,
    @Nullable Reason reason) {

  /** Why a verification failed. */
  public enum Reason {
    RECORD_HASH_MISMATCH,
    CHAIN_LINK_BROKEN,
    MISSING_RECORD,
    CHECKPOINT_SIGNATURE_INVALID,
    CHECKPOINT_CHAIN_BROKEN,
    CHECKPOINT_MISMATCH
  }
}
