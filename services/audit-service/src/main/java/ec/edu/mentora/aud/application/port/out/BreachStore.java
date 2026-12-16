package ec.edu.mentora.aud.application.port.out;

import ec.edu.mentora.aud.domain.Page;
import ec.edu.mentora.aud.domain.breach.AffectedResource;
import ec.edu.mentora.aud.domain.breach.Breach;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The breaches of the current institution. They are only added. */
public interface BreachStore {

  /**
   * The personal data that services reported as read or changed within the period, optionally only
   * by one actor or of one kind.
   */
  List<AffectedResource> reached(
      Instant from, Instant to, @Nullable UUID actorId, @Nullable String resourceType);

  /** Keeps the breach and queues the event that announces it, in the same transaction. */
  void add(Breach breach, List<AffectedResource> affected);

  /** Newest first. */
  Page<Breach> list(int limit, @Nullable String cursor);

  Optional<Breach> find(UUID breachId);

  List<AffectedResource> affectedBy(UUID breachId);
}
