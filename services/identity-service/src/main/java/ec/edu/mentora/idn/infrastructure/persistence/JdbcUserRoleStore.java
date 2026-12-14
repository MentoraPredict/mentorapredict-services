package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Roles and direct permissions of the users in PostgreSQL, isolated by row-level security. A change
 * of either and the event that announces it are written in the same transaction. The event names
 * who is signed in as the author of the change.
 */
@Component
final class JdbcUserRoleStore implements UserRoleStorePort {
  private final InstitutionJdbc db;

  JdbcUserRoleStore(InstitutionJdbc db) {
    this.db = db;
  }

  @Override
  public Optional<Set<String>> find(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            exists(institutionId, userId)
                ? Optional.of(roles(institutionId, userId))
                : Optional.<Set<String>>empty());
  }

  @Override
  public void give(UUID institutionId, UUID userId, String role) {
    change(
        institutionId,
        "insert into idn.user_roles (tenant_id, user_id, role) values (?, ?, ?)"
            + " on conflict do nothing",
        userId,
        Announcement.roleGiven(role));
  }

  @Override
  public void take(UUID institutionId, UUID userId, String role) {
    change(
        institutionId,
        "delete from idn.user_roles where tenant_id = ? and user_id = ? and role = ?",
        userId,
        Announcement.roleTaken(role));
  }

  @Override
  public Optional<List<DirectPermission>> findDirect(UUID institutionId, UUID userId) {
    return db.run(
        institutionId,
        () ->
            exists(institutionId, userId)
                ? Optional.of(direct(institutionId, userId))
                : Optional.<List<DirectPermission>>empty());
  }

  @Override
  public boolean keepDirect(
      UUID institutionId,
      UUID userId,
      DirectPermission permission,
      @Nullable DirectPermission replaced) {
    return db.run(
        institutionId,
        () -> {
          int changed =
              replaced == null
                  ? insert(institutionId, userId, permission)
                  : replace(institutionId, userId, permission, replaced);
          if (changed > 0) {
            announce(institutionId, userId, Announcement.direct(permission, replaced, permission));
          }
          return changed > 0;
        });
  }

  /** Adds nothing when the user already holds one with that effect and permission. */
  private int insert(UUID institutionId, UUID userId, DirectPermission permission) {
    return db.jdbc()
        .update(
            """
            insert into idn.user_permissions (tenant_id, user_id, permission, effect, scopes)
            values (?, ?, ?, ?, ?)
            on conflict (tenant_id, user_id, permission, effect) do nothing
            """,
            institutionId,
            userId,
            permission.permission(),
            permission.effect().name(),
            permission.letters());
  }

  /** Changes nothing when the stored scopes are no longer those that were read. */
  private int replace(
      UUID institutionId, UUID userId, DirectPermission permission, DirectPermission replaced) {
    return db.jdbc()
        .update(
            """
            update idn.user_permissions set scopes = ?
            where tenant_id = ? and user_id = ? and permission = ? and effect = ? and scopes = ?
            """,
            permission.letters(),
            institutionId,
            userId,
            permission.permission(),
            permission.effect().name(),
            replaced.letters());
  }

  @Override
  public void dropDirect(
      UUID institutionId, UUID userId, DirectPermission.Effect effect, String permission) {
    db.run(
        institutionId,
        () -> {
          List<DirectPermission> removed =
              db.jdbc()
                  .query(
                      """
                      delete from idn.user_permissions
                      where tenant_id = ? and user_id = ? and permission = ? and effect = ?
                      returning effect, permission, scopes
                      """,
                      (row, index) -> directPermission(row),
                      institutionId,
                      userId,
                      permission,
                      effect.name());
          removed.forEach(
              gone -> announce(institutionId, userId, Announcement.direct(gone, gone, null)));
          return removed.size();
        });
  }

  /** A statement that changes nothing announces nothing. */
  private void change(UUID institutionId, String statement, UUID userId, Announcement what) {
    db.run(
        institutionId,
        () -> {
          int changed = db.jdbc().update(statement, institutionId, userId, what.role());
          if (changed > 0) {
            announce(institutionId, userId, what);
          }
          return changed;
        });
  }

  private void announce(UUID institutionId, UUID userId, Announcement what) {
    db.jdbc()
        .update(
            "insert into idn.permission_change_outbox (tenant_id, event_id, user_id, role,"
                + " permission, effect, value_before, value_after, actor_id)"
                + " values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            userId,
            what.role(),
            what.permission(),
            what.effect(),
            what.before(),
            what.after(),
            signedIn());
  }

  /** The subject of the token of the request, when somebody is signed in. */
  private static @Nullable UUID signedIn() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      return null;
    }
    try {
      return UUID.fromString(authentication.getName());
    } catch (IllegalArgumentException notAUser) {
      return null;
    }
  }

  /** What changed: a role, or a direct permission with the scopes it covered before and after. */
  private record Announcement(
      @Nullable String role,
      @Nullable String permission,
      @Nullable String effect,
      @Nullable String before,
      @Nullable String after) {

    static Announcement roleGiven(String role) {
      return new Announcement(role, null, null, null, role);
    }

    static Announcement roleTaken(String role) {
      return new Announcement(role, null, null, role, null);
    }

    static Announcement direct(
        DirectPermission named,
        @Nullable DirectPermission before,
        @Nullable DirectPermission after) {
      return new Announcement(
          null, named.permission(), named.effect().name(), covered(before), covered(after));
    }

    private static @Nullable String covered(@Nullable DirectPermission held) {
      return held == null
          ? null
          : held.reach().stream()
              .map(scope -> String.valueOf(scope.code()))
              .collect(Collectors.joining());
    }
  }

  private List<DirectPermission> direct(UUID institutionId, UUID userId) {
    return db.jdbc()
        .query(
            """
            select effect, permission, scopes from idn.user_permissions
            where tenant_id = ? and user_id = ? order by permission, effect
            """,
            (row, index) -> directPermission(row),
            institutionId,
            userId);
  }

  private static DirectPermission directPermission(ResultSet row) throws SQLException {
    return new DirectPermission(
        DirectPermission.Effect.valueOf(row.getString(1)),
        row.getString(2),
        row.getString(3)
            .chars()
            .mapToObj(code -> Scope.of((char) code))
            .collect(Collectors.toSet()));
  }

  private boolean exists(UUID institutionId, UUID userId) {
    return !db.jdbc()
        .query(
            "select 1 from idn.institution_users where tenant_id = ? and user_id = ?",
            (row, index) -> 1,
            institutionId,
            userId)
        .isEmpty();
  }

  private Set<String> roles(UUID institutionId, UUID userId) {
    return new HashSet<>(
        db.jdbc()
            .queryForList(
                "select role from idn.user_roles where tenant_id = ? and user_id = ?",
                String.class,
                institutionId,
                userId));
  }
}
