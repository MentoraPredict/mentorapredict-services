package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The database keeps changes and notes per institution and does not let them be rewritten. */
class HistoryStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  private final UUID institution = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @AfterEach
  void leaveTheInstitution() {
    TenantContext.clear();
  }

  @Test
  void keepsChangesAndNotesWithoutLettingThemChange() {
    InstitutionJdbc db = DATABASE.jdbc();
    JdbcHistoryStore store = new JdbcHistoryStore(db);
    HistorySubject subject = HistorySubject.keycloakConfiguration(institution);
    TenantContext.set(institution);

    HistoryFixture.saved(db, institution, author);
    store.note(institution, subject, author, "Checked");

    var entries = store.latest(institution, subject);
    assertThat(entries).hasSize(2);
    assertThat(entries.get(0).content().note()).isEqualTo("Checked");
    assertThat(entries.get(1).content().changes()).containsExactly(HistoryFixture.REALM);
    assertThatThrownBy(
            () ->
                db.run(
                    institution,
                    () -> db.jdbc().update("delete from idn.history_entries where true")))
        .isInstanceOf(RuntimeException.class);

    UUID other = UUID.randomUUID();
    TenantContext.set(other);
    assertThat(store.latest(other, subject)).isEmpty();
  }
}
