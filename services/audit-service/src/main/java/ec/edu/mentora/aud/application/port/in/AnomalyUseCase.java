package ec.edu.mentora.aud.application.port.in;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.anomaly.AnomalyAlert;
import ec.edu.mentora.aud.domain.anomaly.AnomalyType;
import org.jspecify.annotations.Nullable;

/** Looks for what the audit trail itself shows: odd volumes, missing numbers and silence. */
public interface AnomalyUseCase {

  /** Looks in every institution and returns how many new alerts it raised. */
  int detectAll();

  /** Newest first. */
  Page<AnomalyAlert> list(@Nullable AnomalyType type, int limit, @Nullable String cursor);
}
