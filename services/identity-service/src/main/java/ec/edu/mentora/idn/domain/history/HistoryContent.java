package ec.edu.mentora.idn.domain.history;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Either a change, with its action, or a note someone wrote. */
public record HistoryContent(
    @Nullable HistoryAction action, List<FieldChange> changes, @Nullable String note) {
  public HistoryContent {
    changes = List.copyOf(changes);
  }
}
