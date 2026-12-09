package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes a change in the history. The store that makes the change calls it in its transaction. */
@Component
final class HistoryStatements {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final InstitutionJdbc db;

  HistoryStatements(InstitutionJdbc db) {
    this.db = db;
  }

  void append(UUID institutionId, HistoryRecord record) {
    db.jdbc()
        .update(
            """
            insert into idn.history_entries
                (tenant_id, entry_id, subject_type, subject_id, author_id, action, changes)
            values (?, ?, ?, ?, ?, ?, ?::jsonb)
            """,
            institutionId,
            UUID.randomUUID(),
            record.subject().type().name(),
            record.subject().id(),
            record.authorId(),
            record.action().name(),
            JSON.writeValueAsString(record.changes()));
  }
}
