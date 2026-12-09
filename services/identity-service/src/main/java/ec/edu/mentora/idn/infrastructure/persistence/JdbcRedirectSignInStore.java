package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.session.RedirectSignInStorePort;
import ec.edu.mentora.idn.domain.session.PendingSignIn;
import ec.edu.mentora.idn.domain.session.SignInGrant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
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
}
