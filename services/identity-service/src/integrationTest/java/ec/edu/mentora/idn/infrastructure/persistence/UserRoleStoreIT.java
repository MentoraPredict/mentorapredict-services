package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies the stored roles against PostgreSQL and its row-level security. */
class UserRoleStoreIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startDatabase() {
    DATABASE.start();
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void keepsTheRolesOfAUserInsideTheInstitution() {
    UUID institution = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, UUID.randomUUID(), user);
    JdbcUserRoleStore store = new JdbcUserRoleStore(DATABASE.jdbc());

    TenantContext.set(institution);
    try {
      store.give(institution, user, "DOC");
      store.give(institution, user, "DOC");
      store.give(institution, user, "ADM");
      store.take(institution, user, "ADM");
      assertThat(store.find(institution, user).orElseThrow()).containsExactly("DOC");
    } finally {
      TenantContext.clear();
    }
    UUID other = UUID.randomUUID();
    TenantContext.set(other);
    try {
      assertThat(store.find(other, user)).isEmpty();
    } finally {
      TenantContext.clear();
    }
  }
}
