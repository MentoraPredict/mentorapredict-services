package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** One Keycloak account for one user, and the permission to remove the link. */
class KeycloakLinkStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  private final UUID institution = UUID.randomUUID();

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
  void linksReplacesAndRemoves() {
    TenantContext.set(institution);
    var links = KeycloakLinkFixture.of(DATABASE, institution);
    var store = links.store();
    var one = links.one();
    var two = links.two();
    var record = links.change();

    assertThat(store.link(institution, one.userId(), account("first"), record))
        .isEqualTo(LinkOutcome.LINKED);
    assertThat(store.link(institution, two.userId(), account("first"), record))
        .isEqualTo(LinkOutcome.ACCOUNT_IN_USE);
    assertThat(store.link(institution, UUID.randomUUID(), account("other"), record))
        .isEqualTo(LinkOutcome.USER_NOT_FOUND);
    assertThat(store.link(institution, one.userId(), account("second"), record))
        .isEqualTo(LinkOutcome.LINKED);
    assertThat(store.userOf(institution, "first")).isEmpty();
    assertThat(store.userNamed(institution, one.username())).contains(one.userId());

    store.unlink(institution, one.userId(), record);

    assertThat(store.subjectOf(institution, one.userId())).isEmpty();
  }

  private static KeycloakAccount account(String subject) {
    return new KeycloakAccount(subject, subject + ".user", null, "Ana", "Vega");
  }
}
