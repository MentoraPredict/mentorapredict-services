package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.UserRoleStorePort;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.DirectPermission;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Roles and direct permissions of the users in PostgreSQL, isolated by row-level security. A change
 * of either and the event that announces it are written in the same transaction.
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
        role);
  }

  @Override
  public void take(UUID institutionId, UUID userId, String role) {
    change(
        institutionId,
        "delete from idn.user_roles where tenant_id = ? and user_id = ? and role = ?",
        userId,
        role);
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
            announce(institutionId, userId, null, permission.permission());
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
          int changed =
              db.jdbc()
                  .update(
                      """
                      delete from idn.user_permissions
                      where tenant_id = ? and user_id = ? and permission = ? and effect = ?
                      """,
                      institutionId,
                      userId,
                      permission,
                      effect.name());
          if (changed > 0) {
            announce(institutionId, userId, null, permission);
          }
          return changed;
        });
  }

  /** A statement that changes nothing announces nothing. */
  private void change(UUID institutionId, String statement, UUID userId, String role) {
    db.run(
        institutionId,
        () -> {
          int changed = db.jdbc().update(statement, institutionId, userId, role);
          if (changed > 0) {
            announce(institutionId, userId, role, null);
          }
          return changed;
        });
  }

  private void announce(
      UUID institutionId, UUID userId, @Nullable String role, @Nullable String permission) {
    db.jdbc()
        .update(
            "insert into idn.permission_change_outbox"
                + " (tenant_id, event_id, user_id, role, permission) values (?, ?, ?, ?, ?)",
            institutionId,
            UUID.randomUUID(),
            userId,
            role,
            permission);
  }

  private List<DirectPermission> direct(UUID institutionId, UUID userId) {
    return db.jdbc()
        .query(
            """
            select effect, permission, scopes from idn.user_permissions
            where tenant_id = ? and user_id = ? order by permission, effect
            """,
            (row, index) ->
                new DirectPermission(
                    DirectPermission.Effect.valueOf(row.getString(1)),
                    row.getString(2),
                    row.getString(3)
                        .chars()
                        .mapToObj(code -> Scope.of((char) code))
                        .collect(Collectors.toSet())),
            institutionId,
            userId);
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
