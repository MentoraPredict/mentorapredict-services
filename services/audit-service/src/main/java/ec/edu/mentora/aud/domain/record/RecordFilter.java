package ec.edu.mentora.aud.domain.record;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What a query looks for. Every field that is set narrows the result. */
public record RecordFilter(
    @Nullable UUID actorId,
    @Nullable String resourceType,
    @Nullable UUID resourceId,
    @Nullable RecordKind kind,
    @Nullable String producer,
    @Nullable Instant from,
    @Nullable Instant to) {

  public static RecordFilter none() {
    return new RecordFilter(null, null, null, null, null, null, null);
  }
}
