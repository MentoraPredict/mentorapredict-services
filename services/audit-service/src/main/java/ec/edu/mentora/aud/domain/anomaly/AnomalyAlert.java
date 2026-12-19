package ec.edu.mentora.aud.domain.anomaly;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A finding that someone should look at. An alert blocks and authorizes nothing.
 *
 * @param id the alert
 * @param tenantId the institution
 * @param type what it is about
 * @param detectedAt when it was found
 * @param actorId the actor, when the finding is about one
 * @param producer the producer, when the finding is about one
 * @param dedupKey the same for the same finding, so a job that finds it again does not repeat it
 * @param details what was measured, such as the count and the threshold or the missing numbers
 */
public record AnomalyAlert(
    UUID id,
    UUID tenantId,
    AnomalyType type,
    Instant detectedAt,
    @Nullable UUID actorId,
    @Nullable String producer,
    String dedupKey,
    Map<String, Object> details) {
  public AnomalyAlert {
    details = Map.copyOf(details);
  }
}
