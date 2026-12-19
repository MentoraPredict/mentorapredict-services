package ec.edu.mentora.aud.application.port.in;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.breach.Breach;
import ec.edu.mentora.aud.domain.breach.BreachReport;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The security breaches of the current institution. Every use of them is itself recorded. */
public interface BreachUseCase {

  /** Keeps the breach with the resources its period reached, and announces it. */
  BreachReport register(UUID callerId, NewBreach breach);

  /** Newest first. */
  Page<Breach> list(UUID callerId, int limit, @Nullable String cursor);

  /** The breach, or empty when the institution has none with that id. */
  Optional<BreachReport> read(UUID callerId, UUID breachId);

  /** What someone registers. The fields are those of {@link Breach}. */
  record NewBreach(
      Instant knownAt,
      String summary,
      Instant from,
      Instant to,
      @Nullable UUID actorId,
      @Nullable String resourceType) {}
}
