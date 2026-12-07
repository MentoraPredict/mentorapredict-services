package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.UserSessionStorePort;
import ec.edu.mentora.idn.domain.session.PresentedToken;
import ec.edu.mentora.idn.domain.session.UserSession;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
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
}
