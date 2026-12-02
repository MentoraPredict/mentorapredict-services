package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

/** Publishes committed account events. The event ID stays the same on a retry. */
final class AccountOutboxRelay {
  static final String TOPIC = "mp.a.usuario.v1";
  private final InstitutionJdbc db;
  private final KafkaTemplate<String, String> kafka;
  private final UUID institutionId;
  private final JsonMapper json = JsonMapper.builder().build();

  AccountOutboxRelay(InstitutionJdbc db, KafkaTemplate<String, String> kafka, UUID institutionId) {
    this.db = db;
    this.kafka = kafka;
    this.institutionId = institutionId;
  }

  @Scheduled(fixedDelayString = "${mentora.events.outbox-delay-ms:1000}")
  public void publishPending() {
    TenantContext.set(institutionId);
    try {
      // Revocations first: a failure with the other events must not delay them.
      db.run(institutionId, this::publishRevocation);
      db.run(institutionId, this::publishOne);
      db.run(institutionId, this::publishInvitation);
    } finally {
      TenantContext.clear();
    }
  }

  private Boolean publishRevocation() {
    List<Pending> pending =
        db.jdbc()
            .query(
                """
                select event_id, person_id, account_id, revoked_before
                from idn.session_revocation_outbox
                where tenant_id = ? and published_at is null
                order by revoked_before, event_id
                limit 1 for update skip locked
                """,
                (row, index) ->
                    new Pending(
                        row.getObject(1, UUID.class),
                        row.getObject(2, UUID.class),
                        row.getObject(3, UUID.class),
                        row.getTimestamp(4).toInstant().toString()),
                institutionId);
    if (pending.isEmpty()) {
      return false;
    }
    Pending event = pending.getFirst();
    send(event, "EVT-IDN-SesionesRevocadas", event.revocation());
    db.jdbc()
        .update(
            """
            update idn.session_revocation_outbox set published_at = CURRENT_TIMESTAMP
            where tenant_id = ? and event_id = ?
            """,
            institutionId,
            event.eventId());
    return true;
  }

  private Boolean publishOne() {
    List<Pending> pending =
        db.jdbc()
            .query(
                """
                select event_id, person_id, account_id, occurred_at
                from idn.account_outbox
                where tenant_id = ? and published_at is null
                order by occurred_at, event_id
                limit 1 for update skip locked
                """,
                (row, index) ->
                    new Pending(
                        row.getObject(1, UUID.class),
                        row.getObject(2, UUID.class),
                        row.getObject(3, UUID.class),
                        row.getTimestamp(4).toInstant().toString()),
                institutionId);
    if (pending.isEmpty()) {
      return false;
    }
    Pending event = pending.getFirst();
    send(event, "EVT-IDN-UsuarioCreado", event.account());
    db.jdbc()
        .update(
            """
            update idn.account_outbox set published_at = CURRENT_TIMESTAMP
            where tenant_id = ? and person_id = ?
            """,
            institutionId,
            event.personId());
    return true;
  }

  private Boolean publishInvitation() {
    List<Pending> pending =
        db.jdbc()
            .query(
                """
                select i.event_id, i.person_id, u.keycloak_user_id, i.requested_at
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
                (row, index) ->
                    new Pending(
                        row.getObject(1, UUID.class),
                        row.getObject(2, UUID.class),
                        row.getObject(3, UUID.class),
                        row.getTimestamp(4).toInstant().toString()),
                institutionId);
    if (pending.isEmpty()) {
      return false;
    }
    Pending event = pending.getFirst();
    send(event, "EVT-IDN-InvitacionSolicitada", event.account());
    db.jdbc()
        .update(
            """
            update idn.account_invitations set published_at = CURRENT_TIMESTAMP
            where tenant_id = ? and person_id = ?
            """,
            institutionId,
            event.personId());
    return true;
  }

  private void send(Pending event, String eventType, Map<String, Object> data) {
    String payload =
        json.writeValueAsString(
            Map.of(
                "specversion",
                "1.0",
                "id",
                event.eventId(),
                "type",
                eventType,
                "source",
                "urn:mentora:identity-service",
                "tenantid",
                institutionId,
                "time",
                event.occurredAt(),
                "data",
                data));
    try {
      kafka.send(TOPIC, institutionId + ":" + event.personId(), payload).get(5, TimeUnit.SECONDS);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Account event publication interrupted", interrupted);
    } catch (ExecutionException | TimeoutException failed) {
      throw new IllegalStateException("Account event could not be published", failed);
    }
  }

  private record Pending(UUID eventId, UUID personId, UUID accountId, String occurredAt) {
    Map<String, Object> account() {
      return Map.of("personId", personId, "accountId", accountId);
    }

    /** The data of a revocation, which happened at the moment up to which tokens are rejected. */
    Map<String, Object> revocation() {
      return Map.of("personId", personId, "accountId", accountId, "revokedBefore", occurredAt);
    }
  }
}
