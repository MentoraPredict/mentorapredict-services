package ec.edu.mentora.idn.interfaces.rest.history;

import ec.edu.mentora.idn.domain.history.HistoryEntry;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryItem;
import ec.edu.mentora.idn.interfaces.rest.model.HistoryResponse;
import java.time.ZoneOffset;
import java.util.List;

final class HistoryMapper {
  private HistoryMapper() {}

  static HistoryResponse response(List<HistoryEntry> entries) {
    return new HistoryResponse(entries.stream().map(HistoryMapper::item).toList());
  }

  private static HistoryItem item(HistoryEntry entry) {
    var content = entry.content();
    HistoryItem item =
        new HistoryItem(
            entry.id(),
            entry.at().atOffset(ZoneOffset.UTC),
            entry.author().userId(),
            content.changes().stream().map(HistoryChanges::of).toList());
    if (entry.author().username() != null) {
      item.setAuthorName(entry.author().username());
    }
    if (content.action() != null) {
      item.setAction(HistoryItem.ActionEnum.valueOf(content.action().name()));
    }
    if (content.note() != null) {
      item.setNote(content.note());
    }
    return item;
  }
}
