package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.history.HistoryStorePort;
import ec.edu.mentora.idn.domain.history.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistorySubject;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** The history in PostgreSQL. */
@Component
final class JdbcHistoryStore implements HistoryStorePort {
  /** How many entries a view shows. */
  private static final int LATEST = 100;

  private final InstitutionJdbc db;

  JdbcHistoryStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public List<HistoryEntry> latest(UUID institutionId, HistorySubject subject) {
    return db.run(
        institutionId,
        () ->
            db.jdbc()
                .query(
                    """
                    select h.entry_id, h.occurred_at, h.author_id, l.username, h.action,
                           h.changes::text as changes, h.note
                    from idn.history_entries h
                    left join idn.local_accounts l
                      on l.tenant_id = h.tenant_id and l.user_id = h.author_id
                    where h.tenant_id = ? and h.subject_type = ? and h.subject_id = ?
                    order by h.occurred_at desc, h.entry_id
                    limit ?
                    """,
                    (row, index) -> HistoryRow.read(row),
                    institutionId,
                    subject.type().name(),
                    subject.id(),
                    LATEST));
  }

  @Override
  public void note(UUID institutionId, HistorySubject subject, UUID authorId, String note) {
    db.run(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    """
                    insert into idn.history_entries
                        (tenant_id, entry_id, subject_type, subject_id, author_id, note)
                    values (?, ?, ?, ?, ?, ?)
                    """,
                    institutionId,
                    UUID.randomUUID(),
                    subject.type().name(),
                    subject.id(),
                    authorId,
                    note));
  }
}
