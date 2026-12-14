package ec.edu.mentora.idn.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * Account outboxes of one institution. Each delivery locks the oldest pending event and marks it
 * published in the same transaction, so a failed delivery leaves it pending.
 */
public final class JdbcAccountOutbox {
  private final InstitutionJdbc db;

  public JdbcAccountOutbox(InstitutionJdbc db) {
    this.db = db;
  }

  public boolean deliverRevocation(UUID institutionId, Consumer<OutboxEvent> delivery) {
    return db.run(
        institutionId,
        () -> {
          List<OutboxEvent> pending =
              pending(
                  """
                  select event_id, person_id, account_id, revoked_before
                  from idn.session_revocation_outbox
                  where tenant_id = ? and published_at is null
                  order by revoked_before, event_id
                  limit 1 for update skip locked
                  """,
                  institutionId);
          if (pending.isEmpty()) {
            return false;
          }
          OutboxEvent event = pending.getFirst();
          delivery.accept(event);
          mark(
              """
              update idn.session_revocation_outbox set published_at = CURRENT_TIMESTAMP
              where tenant_id = ? and event_id = ?
              """,
              institutionId,
              event.eventId());
          return true;
        });
  }

  public boolean deliverPermissionChange(UUID institutionId, Consumer<PermissionChange> delivery) {
    return db.run(
        institutionId,
        () -> {
          List<PermissionChange> pending = pendingPermissionChanges(institutionId);
          if (pending.isEmpty()) {
            return false;
          }
          PermissionChange change = pending.getFirst();
          delivery.accept(change);
          mark(
              """
              update idn.permission_change_outbox set published_at = CURRENT_TIMESTAMP
              where tenant_id = ? and event_id = ?
              """,
              institutionId,
              change.event().eventId());
          return true;
        });
  }

  /** A change to what a custom role is, which names no user. */
  public boolean deliverRoleDefinitionChange(
      UUID institutionId, Consumer<RoleDefinitionChange> delivery) {
    return db.run(
        institutionId,
        () -> {
          List<RoleDefinitionChange> pending =
              db.jdbc()
                  .query(
                      """
                      select event_id, role, occurred_at, value_before, value_after, actor_id
                      from idn.permission_change_outbox
                      where tenant_id = ? and user_id is null and published_at is null
                      order by occurred_at, event_id
                      limit 1 for update skip locked
                      """,
                      (row, index) ->
                          new RoleDefinitionChange(
                              row.getObject(1, UUID.class),
                              row.getString(2),
                              row.getTimestamp(3).toInstant().toString(),
                              row.getString(4),
                              row.getString(5),
                              row.getObject(6, UUID.class)),
                      institutionId);
          if (pending.isEmpty()) {
            return false;
          }
          RoleDefinitionChange change = pending.getFirst();
          delivery.accept(change);
          mark(
              """
              update idn.permission_change_outbox set published_at = CURRENT_TIMESTAMP
              where tenant_id = ? and event_id = ?
              """,
              institutionId,
              change.eventId());
          return true;
        });
  }

  private List<PermissionChange> pendingPermissionChanges(UUID institutionId) {
    return db.jdbc()
        .query(
            """
            select c.event_id, u.person_id, c.user_id, c.occurred_at, c.role, c.permission,
                   c.effect, c.value_before, c.value_after, c.actor_id
            from idn.permission_change_outbox c
            join idn.institution_users u
              on u.tenant_id = c.tenant_id and u.user_id = c.user_id
            where c.tenant_id = ? and c.published_at is null
            order by c.occurred_at, c.event_id
            limit 1 for update of c skip locked
            """,
            (row, index) ->
                new PermissionChange(
                    event(row),
                    row.getString(5),
                    row.getString(6),
                    row.getString(7),
                    row.getString(8),
                    row.getString(9),
                    row.getObject(10, UUID.class)),
            institutionId);
  }

  public boolean deliverAccount(UUID institutionId, Consumer<OutboxEvent> delivery) {
    return db.run(
        institutionId,
        () -> {
          List<OutboxEvent> pending =
              pending(
                  """
                  select event_id, person_id, account_id, occurred_at
                  from idn.account_outbox
                  where tenant_id = ? and published_at is null
                  order by occurred_at, event_id
                  limit 1 for update skip locked
                  """,
                  institutionId);
          if (pending.isEmpty()) {
            return false;
          }
          OutboxEvent event = pending.getFirst();
          delivery.accept(event);
          mark(
              """
              update idn.account_outbox set published_at = CURRENT_TIMESTAMP
              where tenant_id = ? and person_id = ?
              """,
              institutionId,
              event.personId());
          return true;
        });
  }

  public boolean deliverInvitation(UUID institutionId, Consumer<OutboxEvent> delivery) {
    return db.run(
        institutionId,
        () -> {
          List<OutboxEvent> pending =
              pending(
                  """
                  select i.event_id, i.person_id, u.user_id, i.requested_at
                  from idn.account_invitations i
                  join idn.institution_users u
                    on u.tenant_id = i.tenant_id and u.person_id = i.person_id
                  join idn.account_outbox o
                    on o.tenant_id = i.tenant_id and o.person_id = i.person_id
                  join idn.known_people p
                    on p.tenant_id = i.tenant_id and p.person_id = i.person_id
                  where i.tenant_id = ? and i.published_at is null and i.sent_at is null
                    and o.published_at is not null and p.registered
                  order by i.requested_at, i.event_id
                  limit 1 for update of i skip locked
                  """,
                  institutionId);
          if (pending.isEmpty()) {
            return false;
          }
          OutboxEvent event = pending.getFirst();
          delivery.accept(event);
          mark(
              """
              update idn.account_invitations set published_at = CURRENT_TIMESTAMP
              where tenant_id = ? and person_id = ?
              """,
              institutionId,
              event.personId());
          return true;
        });
  }

  private List<OutboxEvent> pending(String query, UUID institutionId) {
    return db.jdbc().query(query, (row, index) -> event(row), institutionId);
  }

  /** The first four columns of every outbox query. */
  private static OutboxEvent event(ResultSet row) throws SQLException {
    return new OutboxEvent(
        row.getObject(1, UUID.class),
        row.getObject(2, UUID.class),
        row.getObject(3, UUID.class),
        row.getTimestamp(4).toInstant().toString());
  }

  private void mark(String update, UUID institutionId, UUID key) {
    db.jdbc().update(update, institutionId, key);
  }

  /** An account event waiting in an outbox. The event ID stays the same on a retry. */
  public record OutboxEvent(UUID eventId, UUID personId, UUID accountId, String occurredAt) {}

  /**
   * A role or a direct permission of an account that changed: one of the two, never both.
   *
   * @param effect of a direct permission: {@code GRANT} or {@code DENY}
   * @param before the role held, or the letters of the scopes covered, before the change
   * @param after the same after it; empty when it is no longer held
   * @param actor who made the change, when somebody was signed in
   */
  public record PermissionChange(
      OutboxEvent event,
      @Nullable String role,
      @Nullable String permission,
      @Nullable String effect,
      @Nullable String before,
      @Nullable String after,
      @Nullable UUID actor) {}

  /**
   * What a custom role is that changed.
   *
   * @param before the permissions it had, separated by commas
   * @param after the ones it has now; empty when the role was deleted
   */
  public record RoleDefinitionChange(
      UUID eventId,
      String role,
      String occurredAt,
      @Nullable String before,
      @Nullable String after,
      @Nullable UUID actor) {}
}
