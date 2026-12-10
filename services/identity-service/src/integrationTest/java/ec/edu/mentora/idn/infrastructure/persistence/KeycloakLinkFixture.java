package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import java.util.UUID;

/** Test support: two users of an institution and the store of their links. */
record KeycloakLinkFixture(
    LocalAccount one, LocalAccount two, JdbcKeycloakLinkStore store, HistoryRecord change) {

  static KeycloakLinkFixture of(InvitationDatabase database, UUID institution) {
    var accounts = new LocalAccountFixture(database, institution);
    var one = accounts.createFor(UUID.randomUUID());
    var two = accounts.createFor(UUID.randomUUID());
    return new KeycloakLinkFixture(
        one,
        two,
        new JdbcKeycloakLinkStore(accounts.db(), new HistoryStatements(accounts.db())),
        HistoryRecord.accountUnlinked(one.userId(), two.userId(), "before"));
  }
}
