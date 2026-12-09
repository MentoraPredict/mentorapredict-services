package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.history.FieldChange;
import ec.edu.mentora.idn.domain.history.HistoryAction;
import ec.edu.mentora.idn.domain.history.HistoryAuthor;
import ec.edu.mentora.idn.domain.history.HistoryContent;
import ec.edu.mentora.idn.domain.history.HistoryEntry;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

final class HistoryRow {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private HistoryRow() {}

  static HistoryEntry read(ResultSet row) throws SQLException {
    String action = row.getString("action");
    return new HistoryEntry(
        row.getObject("entry_id", UUID.class),
        row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
        new HistoryAuthor(row.getObject("author_id", UUID.class), row.getString("username")),
        new HistoryContent(
            action == null ? null : HistoryAction.valueOf(action),
            List.of(JSON.readValue(row.getString("changes"), FieldChange[].class)),
            row.getString("note")));
  }
}
