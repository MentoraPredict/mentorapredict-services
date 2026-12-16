package ec.edu.mentora.tenant.infrastructure.persistence;

import ec.edu.mentora.platform.tenant.TenantScope;
import ec.edu.mentora.tenant.application.port.in.HistoryUseCase;
import ec.edu.mentora.tenant.application.port.out.HistoryStorePort;
import ec.edu.mentora.tenant.domain.history.HistoryEntry;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** The history in PostgreSQL, under row level security by {@code tenant_id}. */
final class JdbcHistoryStore implements HistoryStorePort {

  /** How many entries a view shows. */
  private static final int LATEST = 100;

  private final InstitutionJdbc db;

  JdbcHistoryStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public List<HistoryEntry> latest(UUID institutionId, String subject) {
    return inInstitution(
        institutionId,
        () -> {
          List<HistoryEntry> entries = new ArrayList<>(changes(institutionId, subject));
          entries.addAll(notes(institutionId, subject));
          return entries.stream()
              .sorted(Comparator.comparing(HistoryEntry::at).reversed())
              .limit(LATEST)
              .toList();
        });
  }

  @Override
  public void note(UUID institutionId, String subject, @Nullable UUID authorId, String text) {
    inInstitution(
        institutionId,
        () ->
            db.jdbc()
                .update(
                    "insert into ten.history_note (tenant_id, note_id, subject, author_id, note)"
                        + " values (?, ?, ?, ?, ?)",
                    institutionId,
                    UUID.randomUUID(),
                    subject,
                    authorId,
                    text));
  }

  /**
   * One entry per change, with its fields. A module is kept as the subject {@code MODULE} with its
   * code as the field.
   */
  private List<HistoryEntry> changes(UUID institutionId, String subject) {
    boolean module = !HistoryUseCase.INSTITUTION.equals(subject);
    Map<UUID, Row> first = new LinkedHashMap<>();
    Map<UUID, List<HistoryEntry.Change>> fields = new LinkedHashMap<>();
    db.jdbc()
        .query(
            "select change_id, occurred_at, author_id, field, old_value, new_value"
                + " from ten.institution_history where tenant_id = ? and subject = ?"
                + (module ? " and field = ?" : "")
                + " order by occurred_at desc, change_id, field",
            row -> {
              UUID id = row.getObject("change_id", UUID.class);
              if (!first.containsKey(id)) {
                if (first.size() == LATEST) {
                  return;
                }
                first.put(id, Row.read(row));
              }
              fields.computeIfAbsent(id, ignored -> new ArrayList<>()).add(change(module, row));
            },
            module
                ? new Object[] {institutionId, "MODULE", subject}
                : new Object[] {institutionId, "INSTITUTION"});
    HistoryEntry.Action action =
        module ? HistoryEntry.Action.MODULE_UPDATED : HistoryEntry.Action.INSTITUTION_UPDATED;
    return first.entrySet().stream()
        .map(
            entry ->
                new HistoryEntry(
                    entry.getKey(),
                    entry.getValue().at().toInstant(),
                    entry.getValue().authorId(),
                    action,
                    fields.getOrDefault(entry.getKey(), List.of()),
                    null))
        .toList();
  }

  private static HistoryEntry.Change change(boolean module, ResultSet row) throws SQLException {
    return module
        ? new HistoryEntry.Change(
            "enabled", state(row.getString("old_value")), state(row.getString("new_value")))
        : new HistoryEntry.Change(
            row.getString("field"), row.getString("old_value"), row.getString("new_value"));
  }

  /** How the screens say whether a module is on. */
  private static @Nullable String state(@Nullable String enabled) {
    if (enabled == null) {
      return null;
    }
    return Boolean.parseBoolean(enabled) ? "Activo" : "Desactivado";
  }

  private List<HistoryEntry> notes(UUID institutionId, String subject) {
    return db.jdbc()
        .query(
            "select note_id, occurred_at, author_id, note from ten.history_note"
                + " where tenant_id = ? and subject = ? order by occurred_at desc limit ?",
            (row, number) ->
                new HistoryEntry(
                    row.getObject("note_id", UUID.class),
                    row.getTimestamp("occurred_at").toInstant(),
                    row.getObject("author_id", UUID.class),
                    null,
                    List.of(),
                    row.getString("note")),
            institutionId,
            subject,
            LATEST);
  }

  private <T> T inInstitution(UUID institutionId, Supplier<T> operation) {
    return TenantScope.enTenant(institutionId, () -> db.run(institutionId, operation));
  }

  private record Row(Timestamp at, @Nullable UUID authorId) {
    static Row read(ResultSet row) throws SQLException {
      return new Row(row.getTimestamp("occurred_at"), row.getObject("author_id", UUID.class));
    }
  }
}
