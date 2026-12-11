package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.AccountLink;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
public final class JdbcAccountCreationStore implements AccountCreationStorePort {
  private final InstitutionJdbc db;
  private final JdbcAccountLinkRepository links;

  JdbcAccountCreationStore(InstitutionJdbc db) {
    this.db = db;
    this.links = new JdbcAccountLinkRepository(db);
  }

  @Override
  public <T> T forPerson(UUID institutionId, UUID personId, Supplier<T> operation) {
    return db.run(
        institutionId,
        () -> {
          db.jdbc()
              .query(
                  "select pg_advisory_xact_lock(hashtextextended(?, 0))",
                  row -> {},
                  "idn:" + institutionId + ":" + personId);
          return operation.get();
        });
  }

  @Override
  public Optional<UUID> findAccount(UUID institutionId, UUID personId) {
    return db
        .jdbc()
        .query(
            "select keycloak_user_id from idn.institution_users where tenant_id = ? and person_id ="
                + " ? and keycloak_user_id is not null",
            (row, index) -> row.getObject(1, UUID.class),
            institutionId,
            personId)
        .stream()
        .findFirst();
  }

  @Override
  public boolean isUser(UUID institutionId, UUID personId) {
    return !db.jdbc()
        .queryForList(
            "select user_id from idn.institution_users where tenant_id = ? and person_id = ?",
            UUID.class,
            institutionId,
            personId)
        .isEmpty();
  }

  @Override
  public boolean recordCreation(AccountLink link) {
    if (!links.saveIfAbsent(link)) {
      return false;
    }
    db.jdbc()
        .update(
            "insert into idn.account_invitations (tenant_id, person_id) values (?, ?)",
            link.institutionId(),
            link.personId());
    db.jdbc()
        .update(
            """
            insert into idn.account_outbox (tenant_id, person_id, event_id, account_id)
            values (?, ?, ?, ?)
            """,
            link.institutionId(),
            link.personId(),
            UUID.randomUUID(),
            link.keycloakUserId());
    return true;
  }

  /** Writes a link using the caller's transaction and an explicitly scoped tenant. */
  public static final class JdbcAccountLinkRepository {
    private final InstitutionJdbc db;

    public JdbcAccountLinkRepository(InstitutionJdbc db) {
      this.db = Objects.requireNonNull(db);
    }

    /** Saves atomically, enforcing one link per person and account within an institution. */
    public boolean saveIfAbsent(AccountLink link) {
      Objects.requireNonNull(link);
      return db.run(link.institutionId(), () -> insert(link));
    }

    /** The user and the identity Keycloak knows it by are written together. */
    private boolean insert(AccountLink link) {
      int users =
          db.jdbc()
              .update(
                  """
              INSERT INTO idn.institution_users (tenant_id, person_id, keycloak_user_id, user_id)
              VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING
              """,
                  link.institutionId(),
                  link.personId(),
                  link.keycloakUserId(),
                  link.keycloakUserId());
      if (users != 1) {
        return false;
      }
      db.jdbc()
          .update(
              """
          INSERT INTO idn.external_identities (tenant_id, provider_id, subject, user_id)
          VALUES (?, ?, ?, ?)
          """,
              link.institutionId(),
              AccessProviders.ownAccountsId(link.institutionId()),
              link.keycloakUserId().toString(),
              link.keycloakUserId());
      return true;
    }
  }
}
