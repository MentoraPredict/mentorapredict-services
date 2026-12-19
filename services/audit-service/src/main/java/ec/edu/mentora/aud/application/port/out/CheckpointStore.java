package ec.edu.mentora.aud.application.port.out;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.integrity.IntegrityCheckpoint;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** The signed checkpoints of the current institution. */
public interface CheckpointStore {

  Optional<IntegrityCheckpoint> last();

  /** Adds a checkpoint. Fails when another one with that number exists. */
  void append(IntegrityCheckpoint checkpoint);

  /** Newest first. */
  Page<IntegrityCheckpoint> list(int limit, @Nullable String cursor);

  /** All of them, oldest first. */
  List<IntegrityCheckpoint> all();
}
