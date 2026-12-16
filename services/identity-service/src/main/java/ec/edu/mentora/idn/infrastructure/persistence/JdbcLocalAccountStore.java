package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.out.account.LocalAccountStorePort;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Local accounts of one institution, isolated by row-level security. Their rows are never deleted,
 * so a user name that was given is not given again.
 */
@Component
public final class JdbcLocalAccountStore implements LocalAccountStorePort {

  private final InstitutionJdbc db;

  public JdbcLocalAccountStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public <T> T forPerson(UUID institutionId, UUID personId, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          lock("idn:" + institutionId + ":" + personId);
          return operation.get();
        });
  }

  @Override
  public Optional<LocalAccount> find(UUID institutionId, UUID personId) {
    return db.run(
        institutionId,
        () ->
            db
                .jdbc()
                .query(
                    """
                    select a.user_id, a.username, a.password_temporary
                    from idn.local_accounts a
                    join idn.institution_users u
                      on u.tenant_id = a.tenant_id and u.user_id = a.user_id
                    where a.tenant_id = ? and u.person_id = ?
                    """,
                    (row, index) ->
                        new LocalAccount(
                            row.getObject("user_id", UUID.class),
                            row.getString("username"),
                            row.getBoolean("password_temporary")),
                    institutionId,
                    personId)
                .stream()
                .findFirst());
  }

  @Override
  public Set<String> usernamesStartingWith(UUID institutionId, String base) {
    return db.run(
        institutionId,
        () -> {
          lock("idn:username:" + institutionId + ":" + base);
          return new HashSet<>(
              db.jdbc()
                  .queryForList(
                      """
                      select username from idn.local_accounts
                      where tenant_id = ? and starts_with(username, ?)
                      """,
                      String.class,
                      institutionId,
                      base));
        });
  }

  @Override
  @SuppressWarnings("checkstyle:ParameterNumber") // The signature comes from the port.
  public LocalAccount create(
      UUID institutionId, UUID personId, PersonName name, String username, String passwordHash) {
    return db.run(
        institutionId,
        () -> {
          UUID userId = userOf(institutionId, personId);
          db.jdbc()
              .update(
                  """
                  insert into idn.local_accounts (tenant_id, user_id, username, password_hash)
                  values (?, ?, ?, ?)
                  """,
                  institutionId,
                  userId,
                  username,
                  passwordHash);
          db.jdbc()
              .update(
                  """
                  insert into idn.user_profiles
                    (tenant_id, user_id, first_name, second_name, surname)
                  values (?, ?, ?, ?, ?)
                  on conflict (tenant_id, user_id) do update set
                    first_name = excluded.first_name, second_name = excluded.second_name,
                    surname = excluded.surname
                  """,
                  institutionId,
                  userId,
                  name.first(),
                  name.second(),
                  name.surname());
          return new LocalAccount(userId, username, true);
        });
  }

  @Override
  public void renewTemporaryPassword(UUID institutionId, UUID userId, String passwordHash) {
    db.run(
        institutionId,
        () -> {
          int replaced =
              db.jdbc()
                  .update(
                      """
                      update idn.local_accounts
                      set password_hash = ?, failed_attempts = 0, locked_until = null
                      where tenant_id = ? and user_id = ? and password_temporary
                      """,
                      passwordHash,
                      institutionId,
                      userId);
          if (replaced != 1) {
            throw new ServiceUnavailableException("There is no temporary password to replace");
          }
          return replaced;
        });
  }

  /** The user of the person, added to the institution and announced when they were not one. */
  private UUID userOf(UUID institutionId, UUID personId) {
    Optional<UUID> existing =
        db
            .jdbc()
            .queryForList(
                "select user_id from idn.institution_users where tenant_id = ? and person_id = ?",
                UUID.class,
                institutionId,
                personId)
            .stream()
            .findFirst();
    if (existing.isPresent()) {
      return existing.orElseThrow();
    }
    UUID userId = UUID.randomUUID();
    db.jdbc()
        .update(
            "insert into idn.institution_users (tenant_id, person_id, user_id) values (?, ?, ?)",
            institutionId,
            personId,
            userId);
    db.jdbc()
        .update(
            """
            insert into idn.account_outbox (tenant_id, person_id, event_id, account_id)
            values (?, ?, ?, ?)
            """,
            institutionId,
            personId,
            UUID.randomUUID(),
            userId);
    return userId;
  }

  private void lock(String key) {
    db.jdbc().query("select pg_advisory_xact_lock(hashtextextended(?, 0))", row -> {}, key);
  }
}
