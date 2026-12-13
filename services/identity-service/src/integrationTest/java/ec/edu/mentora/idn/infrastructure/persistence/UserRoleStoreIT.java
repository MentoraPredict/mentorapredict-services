package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.PermissionChange;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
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
  void announcesOnlyRealChangesAndKeepsTheEventUntilItIsDelivered() {
    UUID institution = UUID.randomUUID();
    UUID person = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, person, user);
    JdbcUserRoleStore store = new JdbcUserRoleStore(DATABASE.jdbc());
    JdbcAccountOutbox outbox = new JdbcAccountOutbox(DATABASE.jdbc());
    List<PermissionChange> delivered = new ArrayList<>();

    TenantContext.set(institution);
    try {
      store.give(institution, user, "DOC");
      store.give(institution, user, "DOC");
      store.take(institution, user, "ADM");

      assertThatThrownBy(
              () ->
                  outbox.deliverPermissionChange(
                      institution,
                      change -> {
                        delivered.add(change);
                        throw new IllegalStateException("broker unavailable");
                      }))
          .isInstanceOf(IllegalStateException.class);
      assertThat(outbox.deliverPermissionChange(institution, delivered::add)).isTrue();
      assertThat(outbox.deliverPermissionChange(institution, delivered::add)).isFalse();

      assertThat(delivered).hasSize(2);
      assertThat(delivered.get(1)).isEqualTo(delivered.get(0));
      assertThat(delivered.get(0).role()).isEqualTo("DOC");
      assertThat(delivered.get(0).event().personId()).isEqualTo(person);
      assertThat(delivered.get(0).event().accountId()).isEqualTo(user);

      store.take(institution, user, "DOC");
      assertThat(outbox.deliverPermissionChange(institution, delivered::add)).isTrue();
      assertThat(delivered.get(2).event().eventId())
          .isNotEqualTo(delivered.get(0).event().eventId());
    } finally {
      TenantContext.clear();
    }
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
