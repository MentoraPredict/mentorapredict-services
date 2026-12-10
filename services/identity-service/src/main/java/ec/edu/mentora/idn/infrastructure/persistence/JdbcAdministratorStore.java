package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Local accounts without a person, isolated by row-level security. Such a user has its own
 * identifier in the place of the person, and nothing about it goes to the outbox.
 */
@Component
final class JdbcAdministratorStore implements AdministratorStorePort {
  private final InstitutionJdbc db;

  JdbcAdministratorStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public <T> T forUsername(UUID institutionId, String username, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          db.jdbc()
              .query(
                  "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                  row -> {},
                  "idn:username:" + institutionId + ":" + username);
          return operation.get();
        });
  }

  @Override
  public Optional<LocalAccount> find(UUID institutionId, String username) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    """
                    select user_id, username, password_temporary from idn.local_accounts
                    where tenant_id = ? and username = ?
                    """,
                    (row, index) ->
                        new LocalAccount(
                            row.getObject("user_id", UUID.class),
                            row.getString("username"),
                            row.getBoolean("password_temporary")),
                    institutionId,
                    username)
                .stream()
                .findFirst());
  }

  @Override
  public boolean isAdministrative(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            !db.jdbc()
                .query(
                    """
                    select 1 from idn.institution_users
                    where tenant_id = ? and user_id = ? and person_id = user_id
                    """,
                    (row, index) -> 1,
                    institutionId,
                    userId)
                .isEmpty());
  }

  @Override
  public LocalAccount create(UUID institutionId, String username, String passwordHash) {
    return insert(institutionId, username, passwordHash, true);
  }

  @Override
  public LocalAccount createWithLastingPassword(
      UUID institutionId, String username, String passwordHash) {
    return insert(institutionId, username, passwordHash, false);
  }

  private LocalAccount insert(
      UUID institutionId, String username, String passwordHash, boolean temporary) {
    return db.run(
        institutionId,
        () -> {
          UUID userId = UUID.randomUUID();
          db.jdbc()
              .update(
                  """
                  insert into idn.institution_users (tenant_id, person_id, user_id)
                  values (?, ?, ?)
                  """,
                  institutionId,
                  userId,
                  userId);
          db.jdbc()
              .update(
                  """
                  insert into idn.local_accounts
                    (tenant_id, user_id, username, password_hash, password_temporary)
                  values (?, ?, ?, ?, ?)
                  """,
                  institutionId,
                  userId,
                  username,
                  passwordHash,
                  temporary);
          db.jdbc()
              .update(
                  "insert into idn.user_roles (tenant_id, user_id, role) values (?, ?, ?)",
                  institutionId,
                  userId,
                  BaseRole.ADM.name());
          return new LocalAccount(userId, username, temporary);
        });
  }
}
