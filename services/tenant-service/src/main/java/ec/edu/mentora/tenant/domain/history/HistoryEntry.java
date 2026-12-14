package ec.edu.mentora.tenant.domain.history;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One entry of the history of the institution or of a module: a change, with its action, or a note
 * somebody wrote.
 *
 * @param authorId who did it, or null when the token did not identify a person
 */
public record HistoryEntry(
    UUID id,
    Instant at,
    @Nullable UUID authorId,
    @Nullable Action action,
    List<Change> changes,
    @Nullable String note) {

  public HistoryEntry {
    changes = List.copyOf(changes);
  }

  /** What was done. */
  public enum Action {
    INSTITUTION_UPDATED,
    MODULE_UPDATED
  }

  /** One field that changed; null means it had no value, or one that is not written down. */
  public record Change(String field, @Nullable String before, @Nullable String after) {}
}
