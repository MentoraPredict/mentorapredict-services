package ec.edu.mentora.idn.infrastructure.persistence;

import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Writes the announcement of a change of permissions. The store that makes the change calls it in
 * its transaction. The event names who is signed in as the author of the change.
 */
@Component
final class PermissionChangeStatements {

  private final InstitutionJdbc db;

  PermissionChangeStatements(InstitutionJdbc db) {
    this.db = db;
  }

  /** A role or a direct permission of one user. */
  void ofUser(UUID institutionId, UUID userId, Change change) {
    write(institutionId, userId, change);
  }

  /** What a custom role is: no user is named, because it reaches whoever holds it. */
  void roleDefinition(
      UUID institutionId, String role, @Nullable String before, @Nullable String after) {
    write(institutionId, null, new Change(role, null, null, before, after));
  }

  private void write(UUID institutionId, @Nullable UUID userId, Change change) {
    db.jdbc()
        .update(
            "insert into idn.permission_change_outbox (tenant_id, event_id, user_id, role,"
                + " permission, effect, value_before, value_after, actor_id)"
                + " values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            userId,
            change.role(),
            change.permission(),
            change.effect(),
            change.before(),
            change.after(),
            SignedInSubject.current());
  }

  /** A role or a direct permission, never both, with what it was and what it is. */
  record Change(
      @Nullable String role,
      @Nullable String permission,
      @Nullable String effect,
      @Nullable String before,
      @Nullable String after) {}
}
