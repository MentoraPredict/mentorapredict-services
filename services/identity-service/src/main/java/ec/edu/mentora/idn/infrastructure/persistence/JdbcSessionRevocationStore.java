package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Session revocations in PostgreSQL, with the event written in the same transaction. */
@Component
final class JdbcSessionRevocationStore implements SessionRevocationStorePort {
  private final InstitutionJdbc db;

  JdbcSessionRevocationStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<SessionRevocation> revoke(
      UUID institutionId, UUID userId, Instant revokedBefore) {
    return db.run(institutionId, () -> write(institutionId, userId, revokedBefore));
  }

  @Override
  public Optional<SessionRevocation> find(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select revoked_before from idn.session_revocations"
                        + " where tenant_id = ? and user_id = ?",
                    (row, index) ->
                        new SessionRevocation(
                            Objects.requireNonNull(row.getObject(1, OffsetDateTime.class))
                                .toInstant()),
                    institutionId,
                    userId)
                .stream()
                .findFirst());
  }

  @Override
  public boolean isSessionEnded(UUID institutionId, UUID sessionId) {
    return db.run(
        institutionId,
        () ->
            exists(
                "select 1 from idn.user_sessions"
                    + " where tenant_id = ? and session_id = ? and ended_at is not null",
                institutionId,
                sessionId));
  }

  @Override
  public boolean hasProviderAccount(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            exists(
                "select 1 from idn.institution_users"
                    + " where tenant_id = ? and user_id = ? and keycloak_user_id is not null",
                institutionId,
                userId));
  }

  private boolean exists(String query, UUID institutionId, UUID id) {
    return !db.jdbc().queryForList(query, Integer.class, institutionId, id).isEmpty();
  }

  private Optional<SessionRevocation> write(UUID institutionId, UUID userId, Instant moment) {
    Optional<UUID> person = findPerson(institutionId, userId);
    if (person.isEmpty()) {
      return Optional.empty();
    }
    OffsetDateTime stored = keepLatest(institutionId, userId, moment);
    endOpenSessions(institutionId, userId, moment);
    announce(institutionId, person.get(), userId, stored);
    return Optional.of(new SessionRevocation(stored.toInstant()));
  }

  private Optional<UUID> findPerson(UUID institutionId, UUID userId) {
    return db
        .jdbc()
        .query(
            "select person_id from idn.institution_users" + " where tenant_id = ? and user_id = ?",
            (row, index) -> row.getObject(1, UUID.class),
            institutionId,
            userId)
        .stream()
        .findFirst();
  }

  private OffsetDateTime keepLatest(UUID institutionId, UUID userId, Instant moment) {
    return Objects.requireNonNull(
        db.jdbc()
            .queryForObject(
                """
                insert into idn.session_revocations (tenant_id, user_id, revoked_before)
                values (?, ?, ?)
                on conflict (tenant_id, user_id) do update
                set revoked_before =
                    greatest(session_revocations.revoked_before, excluded.revoked_before)
                returning revoked_before
                """,
                OffsetDateTime.class,
                institutionId,
                userId,
                OffsetDateTime.ofInstant(moment, ZoneOffset.UTC)));
  }

  private void endOpenSessions(UUID institutionId, UUID userId, Instant moment) {
    db.jdbc()
        .update(
            "update idn.user_sessions set ended_at = ?"
                + " where tenant_id = ? and user_id = ? and ended_at is null",
            OffsetDateTime.ofInstant(moment, ZoneOffset.UTC),
            institutionId,
            userId);
  }

  private void announce(UUID institutionId, UUID personId, UUID userId, OffsetDateTime moment) {
    db.jdbc()
        .update(
            """
            insert into idn.session_revocation_outbox
                (tenant_id, event_id, person_id, account_id, revoked_before)
            values (?, ?, ?, ?, ?)
            """,
            institutionId,
            UUID.randomUUID(),
            personId,
            userId,
            moment);
  }
}
