package ec.edu.mentora.aud.application.port.out;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import org.jspecify.annotations.Nullable;

/** The alerts of the current institution. */
public interface AnomalyStore {

  /**
   * Adds the alert and queues the event that announces it, in the same transaction. False when an
   * alert with the same dedup key exists.
   */
  boolean add(AnomalyAlert alert);

  /** Newest first. */
  Page<AnomalyAlert> list(@Nullable AnomalyType type, int limit, @Nullable String cursor);
}
