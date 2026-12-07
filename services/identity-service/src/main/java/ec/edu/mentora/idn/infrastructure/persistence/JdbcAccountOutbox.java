package ec.edu.mentora.idn.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Account outboxes of one institution. Each delivery locks the oldest pending event and marks it
 * published in the same transaction, so a failed delivery leaves it pending.
 */
public final class JdbcAccountOutbox {
  private final InstitutionJdbc db;

  public JdbcAccountOutbox(InstitutionJdbc db) {
    this.db = db;
  }

  public JdbcAccountOutbox(DataSource dataSource, PlatformTransactionManager transactions) {
    this(new InstitutionJdbc(dataSource, transactions));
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
    return db.jdbc()
        .query(
            query,
            (row, index) ->
                new OutboxEvent(
                    row.getObject(1, UUID.class),
                    row.getObject(2, UUID.class),
                    row.getObject(3, UUID.class),
                    row.getTimestamp(4).toInstant().toString()),
            institutionId);
  }

  private void mark(String update, UUID institutionId, UUID key) {
    db.jdbc().update(update, institutionId, key);
  }
}
