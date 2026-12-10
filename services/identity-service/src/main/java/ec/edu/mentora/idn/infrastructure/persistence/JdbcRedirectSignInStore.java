package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.RedirectSignInStorePort;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.PendingSignIn.CodeChallenge;
import ec.edu.mentora.idn.domain.session.PendingSignIn.SignInGrant;
import ec.edu.mentora.idn.domain.session.UserSession.SessionClient;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcUserSessionStore.SessionSourceColumns;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

/** Pending sign-ins and one-time codes in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcRedirectSignInStore implements RedirectSignInStorePort {
  private final InstitutionJdbc db;

  JdbcRedirectSignInStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public <T> T inTransaction(UUID institutionId, Supplier<T> operation) {
    return db.run(institutionId, operation);
  }

  @Override
  public void keepPending(UUID institutionId, String stateHash, PendingSignIn pending) {
    db.run(
        institutionId, () -> RedirectStatements.keep(db.jdbc(), institutionId, stateHash, pending));
  }

  @Override
  public Optional<PendingSignIn> takePending(UUID institutionId, String stateHash) {
    return db.run(
        institutionId, () -> RedirectStatements.takePending(db.jdbc(), institutionId, stateHash));
  }

  @Override
  public void keepGrant(UUID institutionId, String codeHash, SignInGrant grant) {
    db.run(institutionId, () -> RedirectStatements.keep(db.jdbc(), institutionId, codeHash, grant));
  }

  @Override
  public Optional<SignInGrant> takeGrant(UUID institutionId, String codeHash) {
    return db.run(
        institutionId, () -> RedirectStatements.takeGrant(db.jdbc(), institutionId, codeHash));
  }

  /**
   * The statements of a sign-in with a provider. Each runs inside the institution's transaction.
   */
  private static final class RedirectStatements {
    private RedirectStatements() {}

    static int keep(
        JdbcTemplate jdbc, UUID institutionId, String stateHash, PendingSignIn pending) {
      // Nobody comes back for these, so they are forgotten when another one starts.
      jdbc.update(
          "delete from idn.redirect_sign_ins where tenant_id = ? and expires_at < clock_timestamp()",
          institutionId);
      jdbc.update(
          "delete from idn.sign_in_codes where tenant_id = ? and expires_at < clock_timestamp()",
          institutionId);
      return jdbc.update(
          """
          insert into idn.redirect_sign_ins
              (tenant_id, state_hash, method_id, client, return_to, code_challenge, expires_at)
          values (?, ?, ?, ?, ?, ?, ?)
          """,
          institutionId,
          stateHash,
          pending.methodId(),
          pending.client().name(),
          pending.returnTo().toString(),
          pending.challenge().value(),
          OffsetDateTime.ofInstant(pending.expiresAt(), ZoneOffset.UTC));
    }

    static Optional<PendingSignIn> takePending(
        JdbcTemplate jdbc, UUID institutionId, String stateHash) {
      return jdbc
          .query(
              """
              delete from idn.redirect_sign_ins where tenant_id = ? and state_hash = ?
              returning method_id, client, return_to, code_challenge, expires_at
              """,
              new PendingSignInRow(),
              institutionId,
              stateHash)
          .stream()
          .findFirst();
    }

    static int keep(JdbcTemplate jdbc, UUID institutionId, String codeHash, SignInGrant grant) {
      return jdbc.update(
          """
          insert into idn.sign_in_codes
              (tenant_id, code_hash, user_id, client, code_challenge, method,
               authentication_methods, expires_at)
          values (?, ?, ?, ?, ?, ?, ?, ?)
          """,
          institutionId,
          codeHash,
          grant.userId(),
          grant.client().name(),
          grant.challenge().value(),
          grant.source().method().name(),
          SessionSourceColumns.methods(grant.source()),
          OffsetDateTime.ofInstant(grant.expiresAt(), ZoneOffset.UTC));
    }

    static Optional<SignInGrant> takeGrant(JdbcTemplate jdbc, UUID institutionId, String codeHash) {
      return jdbc
          .query(
              """
              delete from idn.sign_in_codes where tenant_id = ? and code_hash = ?
              returning user_id, client, code_challenge, method, authentication_methods, expires_at
              """,
              new SignInGrantRow(),
              institutionId,
              codeHash)
          .stream()
          .findFirst();
    }

    /** Reads one pending sign-in. */
    private static final class PendingSignInRow implements RowMapper<PendingSignIn> {
      @Override
      public PendingSignIn mapRow(ResultSet row, int index) throws SQLException {
        return new PendingSignIn(
            Objects.requireNonNull(row.getObject("method_id", UUID.class)),
            SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
            URI.create(Objects.requireNonNull(row.getString("return_to"))),
            new CodeChallenge(Objects.requireNonNull(row.getString("code_challenge"))),
            Objects.requireNonNull(row.getObject("expires_at", OffsetDateTime.class)).toInstant());
      }
    }

    /** Reads what a one-time code stands for. */
    private static final class SignInGrantRow implements RowMapper<SignInGrant> {
      @Override
      public SignInGrant mapRow(ResultSet row, int index) throws SQLException {
        return new SignInGrant(
            Objects.requireNonNull(row.getObject("user_id", UUID.class)),
            SessionClient.valueOf(Objects.requireNonNull(row.getString("client"))),
            new CodeChallenge(Objects.requireNonNull(row.getString("code_challenge"))),
            SessionSourceColumns.read(row),
            Objects.requireNonNull(row.getObject("expires_at", OffsetDateTime.class)).toInstant());
      }
    }
  }
}
