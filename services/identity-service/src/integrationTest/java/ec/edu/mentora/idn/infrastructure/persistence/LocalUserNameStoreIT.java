package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies that the stored user names stay different, and inside their institution. */
class LocalUserNameStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  private final UUID institution = UUID.randomUUID();
  private final LocalAccountFixture accounts = new LocalAccountFixture(DATABASE, institution);

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @AfterEach
  void clear() {
    TenantContext.clear();
  }

  @Test
  void givesDifferentUserNamesToPeopleWithTheSameNames() {
    TenantContext.set(institution);
    UUID first = UUID.randomUUID();

    assertThat(accounts.createFor(first).username()).isEqualTo("mjperez");
    assertThat(accounts.createFor(UUID.randomUUID()).username()).isEqualTo("mjperez1");
    assertThat(accounts.store().find(institution, first).orElseThrow().temporaryPassword())
        .isTrue();
  }

  @Test
  void anotherInstitutionSeesNothing() {
    TenantContext.set(institution);
    UUID person = UUID.randomUUID();
    accounts.createFor(person);
    UUID other = UUID.randomUUID();
    TenantContext.set(other);

    assertThat(accounts.store().find(other, person)).isEmpty();
    assertThat(accounts.store().usernamesStartingWith(other, "mjperez")).isEmpty();
  }
}
