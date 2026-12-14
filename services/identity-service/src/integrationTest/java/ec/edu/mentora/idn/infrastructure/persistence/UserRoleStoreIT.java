package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import ec.edu.mentora.idn.domain.role.DirectPermission.Effect;
import ec.edu.mentora.idn.infrastructure.persistence.JdbcAccountOutbox.PermissionChange;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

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
    JdbcUserRoleStore store = roleStore();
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
      assertThat(delivered.get(0).before()).isNull();
      assertThat(delivered.get(0).after()).isEqualTo("DOC");
      assertThat(delivered.get(0).actor()).isNull();
      assertThat(delivered.get(0).event().personId()).isEqualTo(person);
      assertThat(delivered.get(0).event().accountId()).isEqualTo(user);
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void namesWhoRemovedTheRoleAndTheValueItHad() {
    UUID institution = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, UUID.randomUUID(), user);
    JdbcUserRoleStore store = roleStore();
    JdbcAccountOutbox outbox = new JdbcAccountOutbox(DATABASE.jdbc());
    List<PermissionChange> delivered = new ArrayList<>();

    TenantContext.set(institution);
    try {
      store.give(institution, user, "DOC");
      assertThat(outbox.deliverPermissionChange(institution, delivered::add)).isTrue();

      UUID administrator = UUID.randomUUID();
      SecurityContextHolder.getContext()
          .setAuthentication(
              UsernamePasswordAuthenticationToken.authenticated(
                  administrator.toString(), "n/a", List.of()));
      store.take(institution, user, "DOC");
      assertThat(outbox.deliverPermissionChange(institution, delivered::add)).isTrue();
      assertThat(delivered.get(1).event().eventId())
          .isNotEqualTo(delivered.get(0).event().eventId());
      assertThat(delivered.get(1).before()).isEqualTo("DOC");
      assertThat(delivered.get(1).after()).isNull();
      assertThat(delivered.get(1).actor()).isEqualTo(administrator);
    } finally {
      SecurityContextHolder.clearContext();
      TenantContext.clear();
    }
  }

  @Test
  void writesADirectPermissionOverTheValueItReplacesAndAnnouncesOnlyRealChanges() {
    UUID institution = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, UUID.randomUUID(), user);
    JdbcUserRoleStore store = roleStore();
    DirectPermission denial = direct(Effect.DENY, Scope.TUTORED);
    DirectPermission wider = direct(Effect.DENY);
    DirectPermission grant = direct(Effect.GRANT, Scope.CLASSES);

    TenantContext.set(institution);
    try {
      assertThat(store.keepDirect(institution, user, denial, null)).isTrue();
      assertThat(store.keepDirect(institution, user, wider, null)).isFalse();
      assertThat(store.keepDirect(institution, user, grant, null)).isTrue();
      assertThat(store.findDirect(institution, user).orElseThrow()).containsExactly(denial, grant);

      assertThat(store.keepDirect(institution, user, wider, denial)).isTrue();
      assertThat(store.keepDirect(institution, user, denial, denial)).isFalse();
      store.dropDirect(institution, user, Effect.GRANT, "grd.grade.read");
      store.dropDirect(institution, user, Effect.GRANT, "grd.grade.read");
      assertThat(store.findDirect(institution, user).orElseThrow()).containsExactly(wider);
      assertAnnounced(institution, wider);
    } finally {
      TenantContext.clear();
    }
  }

  /** The four changes of the direct permission, each with the reach it had and the one it got. */
  private void assertAnnounced(UUID institution, DirectPermission wider) {
    List<PermissionChange> changes = permissionChanges(institution);
    assertThat(changes)
        .hasSize(4)
        .allSatisfy(
            change -> {
              assertThat(change.role()).isNull();
              assertThat(change.permission()).isEqualTo("grd.grade.read");
            });
    // The denial without scopes reaches every scope of the permission.
    String every =
        wider.reach().stream()
            .map(scope -> String.valueOf(scope.code()))
            .collect(Collectors.joining());
    assertThat(changes)
        .extracting(PermissionChange::effect, PermissionChange::before, PermissionChange::after)
        .containsExactly(
            tuple("DENY", null, "t"),
            tuple("GRANT", null, "c"),
            tuple("DENY", "t", every),
            tuple("GRANT", "c", null));
  }

  @Test
  void keepsDirectPermissionsInsideTheInstitutionEvenWithoutAFilter() {
    UUID institution = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    InstitutionJdbc db = DATABASE.jdbc();
    DATABASE.seed(db, institution, UUID.randomUUID(), user);
    JdbcUserRoleStore store = new JdbcUserRoleStore(db, new PermissionChangeStatements(db));

    TenantContext.set(institution);
    try {
      store.keepDirect(institution, user, direct(Effect.GRANT, Scope.CLASSES), null);
    } finally {
      TenantContext.clear();
    }
    UUID other = UUID.randomUUID();
    String all = "select count(*) from idn.user_permissions";
    String foreign = "insert into idn.user_permissions values (?, ?, 'aud.log.read', 'GRANT', 'i')";
    TenantContext.set(other);
    try {
      assertThat(store.findDirect(other, user)).isEmpty();
      assertThat(db.run(other, () -> db.jdbc().queryForList(all, Integer.class)))
          .containsExactly(0);
      assertThatThrownBy(() -> db.run(other, () -> db.jdbc().update(foreign, institution, user)))
          .hasStackTraceContaining("row-level security");
    } finally {
      TenantContext.clear();
    }
  }

  @Test
  void keepsTheRolesOfAUserInsideTheInstitution() {
    UUID institution = UUID.randomUUID();
    UUID user = UUID.randomUUID();
    DATABASE.seed(DATABASE.jdbc(), institution, UUID.randomUUID(), user);
    JdbcUserRoleStore store = roleStore();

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

  private static DirectPermission direct(Effect effect, Scope... scopes) {
    return new DirectPermission(effect, "grd.grade.read", Set.of(scopes));
  }

  private static List<PermissionChange> permissionChanges(UUID institution) {
    JdbcAccountOutbox outbox = new JdbcAccountOutbox(DATABASE.jdbc());
    List<PermissionChange> delivered = new ArrayList<>();
    while (outbox.deliverPermissionChange(institution, delivered::add)) {
      assertThat(delivered).hasSizeLessThanOrEqualTo(10);
    }
    return delivered;
  }

  /** One connection for the change and its announcement, as in the service. */
  private static JdbcUserRoleStore roleStore() {
    InstitutionJdbc db = DATABASE.jdbc();
    return new JdbcUserRoleStore(db, new PermissionChangeStatements(db));
  }
}
