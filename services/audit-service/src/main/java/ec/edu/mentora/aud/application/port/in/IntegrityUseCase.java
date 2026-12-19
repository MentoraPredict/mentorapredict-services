package ec.edu.mentora.aud.application.port.in;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import ec.edu.mentora.aud.domain.integrity.IntegrityVerification;
import org.jspecify.annotations.Nullable;

/** Seals the chain with signed checkpoints and checks that nothing changed since. */
public interface IntegrityUseCase {

  /** Seals every institution that has records not yet covered. Returns how many it sealed. */
  int sealAll();

  /** Checks the chain and its checkpoints of every institution, and raises an alert on failure. */
  int verifyAll();

  /** Checks the chain of the current institution from the given record, or from the first. */
  IntegrityVerification verify(@Nullable Long fromRecordNumber);

  /** Newest first. */
  Page<IntegrityCheckpoint> list(int limit, @Nullable String cursor);
}
