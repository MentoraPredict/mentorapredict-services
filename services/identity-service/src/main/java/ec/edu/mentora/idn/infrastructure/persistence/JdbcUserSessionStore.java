package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.session.UserSession;
import ec.edu.mentora.idn.domain.session.UserSession.PresentedToken;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.domain.session.UserSession.SessionSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Sessions and the hashes of their tokens in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcUserSessionStore implements UserSessionStorePort {
  private final InstitutionJdbc db;

  JdbcUserSessionStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    return db.run(institutionId, operation);
  }

  @Override
  public void open(UUID institutionId, UserSession session, String tokenHash) {
    db.run(
        institutionId, () -> SessionStatements.open(db.jdbc(), institutionId, session, tokenHash));
  }

  @Override
  public Optional<PresentedToken> present(UUID institutionId, String tokenHash) {
    return db.run(
        institutionId, () -> SessionStatements.present(db.jdbc(), institutionId, tokenHash));
  }

  @Override
  public void rotate(UUID institutionId, UserSession renewed, String usedHash, String nextHash) {
    db.run(
        institutionId,
        () -> {
          SessionStatements.use(db.jdbc(), institutionId, usedHash);
          return SessionStatements.extend(db.jdbc(), institutionId, renewed, nextHash);
        });
  }

  @Override
  public void end(UUID institutionId, UUID sessionId, Instant moment) {
    db.run(institutionId, () -> SessionStatements.end(db.jdbc(), institutionId, sessionId, moment));
  }

  @Override
  public void endAllOf(UUID institutionId, UUID userId, @Nullable UUID kept, Instant moment) {
    db.run(
        institutionId,
        () ->
            SessionStatements.endAllOf(
                db.jdbc(), new UserScope(institutionId, userId, kept), moment));
  }

  /**
   * The statements of the sessions. Each one must run inside the transaction of the institution.
   */
  private static final class SessionStatements {
    private SessionStatements() {}

    static int open(JdbcTemplate jdbc, UUID institutionId, UserSession session, String tokenHash) {
      jdbc.update(
          """
          insert into idn.user_sessions
              (tenant_id, session_id, user_id, client, started_at, idle_until, method,
               authentication_methods)
          values (?, ?, ?, ?, ?, ?, ?, ?)
          """,
          institutionId,
          session.id(),
          session.userId(),
          session.client().name(),
          at(session.startedAt()),
          at(session.idleUntil()),
          session.source().method().name(),
          SessionSourceColumns.methods(session.source()));
      return addToken(jdbc, institutionId, session.id(), tokenHash);
    }

    /**
     * Locks the session before reading whether its token was used: a statement after the lock sees
     * what another renewal committed while this one waited.
     */
    static Optional<PresentedToken> present(
        JdbcTemplate jdbc, UUID institutionId, String tokenHash) {
      Optional<UserSession> session =
          jdbc
              .query(
                  """
                  select s.session_id, s.user_id, s.client, s.started_at, s.idle_until, s.ended_at,
                      s.method, s.authentication_methods
                  from idn.user_sessions s
                  where s.tenant_id = ? and s.session_id =
                      (select t.session_id from idn.refresh_tokens t
                       where t.tenant_id = ? and t.token_hash = ?)
                  for update
                  """,
                  new UserSessionRow(),
                  institutionId,
                  institutionId,
                  tokenHash)
              .stream()
              .findFirst();
      return session.map(found -> new PresentedToken(found, used(jdbc, institutionId, tokenHash)));
    }

    static void use(JdbcTemplate jdbc, UUID institutionId, String tokenHash) {
      int used =
          jdbc.update(
              "update idn.refresh_tokens set used_at = clock_timestamp()"
                  + " where tenant_id = ? and token_hash = ? and used_at is null",
              institutionId,
              tokenHash);
      if (used != 1) {
        throw new IllegalStateException("The token had already been used");
      }
    }

    static int extend(JdbcTemplate jdbc, UUID institutionId, UserSession renewed, String nextHash) {
      jdbc.update(
          "update idn.user_sessions set idle_until = ? where tenant_id = ? and session_id = ?",
          at(renewed.idleUntil()),
          institutionId,
          renewed.id());
      return addToken(jdbc, institutionId, renewed.id(), nextHash);
    }

    static int end(JdbcTemplate jdbc, UUID institutionId, UUID sessionId, Instant moment) {
      return jdbc.update(
          "update idn.user_sessions set ended_at = ?"
              + " where tenant_id = ? and session_id = ? and ended_at is null",
          at(moment),
          institutionId,
          sessionId);
    }

    static int endAllOf(JdbcTemplate jdbc, UserScope scope, Instant moment) {
      return jdbc.update(
          "update idn.user_sessions set ended_at = ?"
              + " where tenant_id = ? and user_id = ? and ended_at is null"
              + " and session_id is distinct from ?::uuid",
          at(moment),
          scope.institutionId(),
          scope.userId(),
          scope.kept());
    }

    private static int addToken(
        JdbcTemplate jdbc, UUID institutionId, UUID sessionId, String tokenHash) {
      return jdbc.update(
          "insert into idn.refresh_tokens (tenant_id, token_hash, session_id) values (?, ?, ?)",
          institutionId,
          tokenHash,
          sessionId);
    }

    private static boolean used(JdbcTemplate jdbc, UUID institutionId, String tokenHash) {
      return Boolean.TRUE.equals(
          jdbc.queryForObject(
              "select used_at is not null from idn.refresh_tokens"
                  + " where tenant_id = ? and token_hash = ?",
              Boolean.class,
              institutionId,
              tokenHash));
    }

    private static OffsetDateTime at(Instant moment) {
      return OffsetDateTime.ofInstant(moment, ZoneOffset.UTC);
    }

    /** Reads one session. */
    private static final class UserSessionRow implements RowMapper<UserSession> {

      @Override
      public UserSession mapRow(ResultSet row, int index) throws SQLException {
        OffsetDateTime ended = row.getObject("ended_at", OffsetDateTime.class);
        return new UserSession(
            Objects.requireNonNull(row.getObject("session_id", UUID.class)),
            Objects.requireNonNull(row.getObject("user_id", UUID.class)),
            SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
            SessionSourceColumns.read(row),
            moment(row, "started_at"),
            moment(row, "idle_until"),
            ended == null ? null : ended.toInstant());
      }

      private static Instant moment(ResultSet row, String column) throws SQLException {
        return Objects.requireNonNull(row.getObject(column, OffsetDateTime.class)).toInstant();
      }
    }
  }

  /** The sessions of one user of an institution, except the kept one, if any. */
  private record UserScope(UUID institutionId, UUID userId, @Nullable UUID kept) {}

  /** The columns {@code method} and {@code authentication_methods}, which keep a session source. */
  static final class SessionSourceColumns {
    private static final String SEPARATOR = " ";

    private SessionSourceColumns() {}

    static String methods(SessionSource source) {
      return String.join(SEPARATOR, source.authenticationMethods());
    }

    static SessionSource read(ResultSet row) throws SQLException {
      return new SessionSource(
          ProviderKind.valueOf(Objects.requireNonNull(row.getString("method"))),
          Arrays.asList(
              Objects.requireNonNull(row.getString("authentication_methods"))
                  .split(SEPARATOR, -1)));
    }
  }
}
