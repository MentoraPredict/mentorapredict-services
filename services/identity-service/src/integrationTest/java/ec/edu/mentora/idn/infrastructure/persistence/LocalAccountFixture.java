package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.UUID;

/** Test support: creates the local accounts of one institution as the use case does. */
final class LocalAccountFixture {
  static final String HASH = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA";
  private static final PersonName NAME = new PersonName("María", "José", "Pérez");

  private final InstitutionJdbc db;
  private final JdbcLocalAccountStore store;
  private final UUID institution;

  LocalAccountFixture(InvitationDatabase database, UUID institution) {
    this.db = database.jdbc();
    this.store = new JdbcLocalAccountStore(db);
    this.institution = institution;
  }

  InstitutionJdbc db() {
    return db;
  }

  JdbcLocalAccountStore store() {
    return store;
  }

  /** Gives a person who shares their names with every other one a local account. */
  LocalAccount createFor(UUID person) {
    return store.forPerson(
        institution,
        person,
        () ->
            store.create(
                institution,
                person,
                NAME,
                NAME.username(store.usernamesStartingWith(institution, NAME.usernameBase())),
                HASH));
  }

  int delete(UUID user) {
    return db.run(
        institution,
        () -> db.jdbc().update("delete from idn.local_accounts where user_id = ?", user));
  }

  int count(String from, UUID value) {
    return db.run(
        institution,
        () -> db.jdbc().queryForObject("select count(*) from " + from, Integer.class, value));
  }
}
