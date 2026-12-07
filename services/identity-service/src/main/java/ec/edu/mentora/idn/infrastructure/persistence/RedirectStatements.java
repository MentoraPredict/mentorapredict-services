package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.SignInGrant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** The statements of a sign-in with a provider. Each runs inside the institution's transaction. */
final class RedirectStatements {
  private RedirectStatements() {}

  static int keep(JdbcTemplate jdbc, UUID institutionId, String stateHash, PendingSignIn pending) {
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
}
