package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.authorizer.RecentRevocationsPort;
import ec.edu.mentora.idn.domain.session.EndedSession;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import ec.edu.mentora.idn.domain.session.UserRevocation;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

/** The recent session revocations in PostgreSQL. */
public final class JdbcRecentRevocations implements RecentRevocationsPort {
  private final InstitutionJdbc db;

  public JdbcRecentRevocations(DataSource dataSource, PlatformTransactionManager transactions) {
    this(new InstitutionJdbc(dataSource, transactions));
  }

  JdbcRecentRevocations(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public List<UserRevocation> revokedAfter(UUID institutionId, Instant moment) {
    return db.run(
        institutionId,
        () ->
            db.jdbc()
                .query(
                    "select user_id, revoked_before from idn.session_revocations"
                        + " where tenant_id = ? and revoked_before > ?",
                    (row, index) ->
                        new UserRevocation(
                            Objects.requireNonNull(row.getObject(1, UUID.class)),
                            new SessionRevocation(
                                Objects.requireNonNull(row.getObject(2, OffsetDateTime.class))
                                    .toInstant())),
                    institutionId,
                    OffsetDateTime.ofInstant(moment, ZoneOffset.UTC)));
  }

  @Override
  public List<EndedSession> sessionsEndedAfter(UUID institutionId, Instant moment) {
    return db.run(
        institutionId,
        () ->
            db.jdbc()
                .query(
                    "select session_id, ended_at from idn.user_sessions"
                        + " where tenant_id = ? and ended_at > ?",
                    (row, index) ->
                        new EndedSession(
                            Objects.requireNonNull(row.getObject(1, UUID.class)),
                            Objects.requireNonNull(row.getObject(2, OffsetDateTime.class))
                                .toInstant()),
                    institutionId,
                    OffsetDateTime.ofInstant(moment, ZoneOffset.UTC)));
  }
}
