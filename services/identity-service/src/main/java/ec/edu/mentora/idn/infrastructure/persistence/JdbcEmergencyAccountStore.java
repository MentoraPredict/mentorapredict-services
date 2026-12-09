package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.emergency.EmergencyAccountStorePort;
import ec.edu.mentora.idn.domain.emergency.EmergencyAccount;
import ec.edu.mentora.idn.domain.emergency.EmergencyUse;
import ec.edu.mentora.idn.domain.emergency.EmergencyUsername;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** Emergency accounts in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcEmergencyAccountStore implements EmergencyAccountStorePort {
  private final InstitutionJdbc db;

  JdbcEmergencyAccountStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<EmergencyAccount> find(UUID institutionId, EmergencyUsername username) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    "select account_id, username, active, password_hash, second_factor,"
                        + " last_used_step, failed_attempts, locked_until"
                        + " from idn.emergency_accounts where tenant_id = ? and username = ?",
                    new EmergencyAccountRow(),
                    institutionId,
                    username.value())
                .stream()
                .findFirst());
  }

  @Override
  public boolean hasActive(UUID institutionId) {
    return db.run(
        institutionId,
        () ->
            Boolean.TRUE.equals(
                db.jdbc()
                    .queryForObject(
                        "select exists (select 1 from idn.emergency_accounts"
                            + " where tenant_id = ? and active)",
                        Boolean.class,
                        institutionId)));
  }

  @Override
  public void save(UUID institutionId, EmergencyAccount account) {
    db.run(institutionId, () -> EmergencyStatements.save(db.jdbc(), institutionId, account));
  }

  @Override
  public void record(UUID institutionId, EmergencyUse use) {
    db.run(institutionId, () -> EmergencyStatements.record(db.jdbc(), institutionId, use));
  }

  @Override
  public <T> T inTransaction(UUID institutionId, String username, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          db.jdbc()
              .query(
                  "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                  row -> {},
                  "idn:emergency:"
                      + institutionId
                      + ":"
                      + username.strip().toLowerCase(Locale.ROOT));
          return operation.get();
        });
  }
}
