package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.account.AccountCreationStorePort;
import ec.edu.mentora.idn.domain.account.AccountLink;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.springframework.transaction.PlatformTransactionManager;

final class JdbcAccountCreationStore implements AccountCreationStorePort {
  private final InstitutionJdbc db;
  private final JdbcAccountLinkRepository links;

  JdbcAccountCreationStore(InstitutionJdbc db, JdbcAccountLinkRepository links) {
    this.db = db;
    this.links = links;
  }

  JdbcAccountCreationStore(
      InstitutionJdbc db, DataSource dataSource, PlatformTransactionManager transactions) {
    this(db, new JdbcAccountLinkRepository(dataSource, transactions));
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
}
