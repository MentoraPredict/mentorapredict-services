package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.in.role.CustomRoleUseCase.DeleteOutcome;
import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Custom roles in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcCustomRoleStore implements CustomRoleStorePort {
  private final InstitutionJdbc db;
  private final PermissionChangeStatements changes;

  JdbcCustomRoleStore(InstitutionJdbc db, PermissionChangeStatements changes) {
    this.db = db;
    this.changes = changes;
  }

  @Override
  public boolean save(UUID institutionId, CustomRole role) {
    return db.run(
        institutionId,
        () -> {
          int inserted =
              db.jdbc()
                  .update(
                      """
                      insert into idn.custom_roles (tenant_id, role_id, name) values (?, ?, ?)
                      on conflict (tenant_id, lower(name)) do nothing
                      """,
                      institutionId,
                      role.id(),
                      role.name());
          if (inserted == 0) {
            return false;
          }
          writePermissions(institutionId, role);
          return true;
        });
  }

  @Override
  public SaveOutcome replace(UUID institutionId, CustomRole role) {
    return db.run(
        institutionId,
        () -> {
          String before = lockedPermissions(institutionId, role.id()).orElse(null);
          if (before == null) {
            return SaveOutcome.NOT_FOUND;
          }
          if (nameTaken(institutionId, role)) {
            return SaveOutcome.NAME_TAKEN;
          }
          db.jdbc()
              .update(
                  "update idn.custom_roles set name = ? where tenant_id = ? and role_id = ?",
                  role.name(),
                  institutionId,
                  role.id());
          String after = String.join(",", new TreeSet<>(role.permissions()));
          if (!after.equals(before)) {
            deletePermissions(institutionId, role.id());
            writePermissions(institutionId, role);
            changes.roleDefinition(institutionId, role.tokenValue(), before, after);
          }
          return SaveOutcome.SAVED;
        });
  }

  @Override
  public DeleteOutcome delete(UUID institutionId, UUID roleId) {
    return db.run(
        institutionId,
        () -> {
          String before = lockedPermissions(institutionId, roleId).orElse(null);
          if (before == null) {
            return DeleteOutcome.NOT_FOUND;
          }
          String token = CustomRole.tokenValue(roleId);
          if (!db.jdbc()
              .queryForList(
                  "select user_id from idn.user_roles where tenant_id = ? and role = ? limit 1",
                  UUID.class,
                  institutionId,
                  token)
              .isEmpty()) {
            return DeleteOutcome.IN_USE;
          }
          deletePermissions(institutionId, roleId);
          db.jdbc()
              .update(
                  "delete from idn.custom_roles where tenant_id = ? and role_id = ?",
                  institutionId,
                  roleId);
          changes.roleDefinition(institutionId, token, before, null);
          return DeleteOutcome.DELETED;
        });
  }

  /**
   * The permissions of the role, holding it until the transaction ends; empty when there is none.
   */
  private Optional<String> lockedPermissions(UUID institutionId, UUID roleId) {
    boolean exists =
        !db.jdbc()
            .queryForList(
                "select role_id from idn.custom_roles where tenant_id = ? and role_id = ?"
                    + " for update",
                UUID.class,
                institutionId,
                roleId)
            .isEmpty();
    if (!exists) {
      return Optional.empty();
    }
    return Optional.of(
        String.join(
            ",",
            new TreeSet<>(
                db.jdbc()
                    .queryForList(
                        "select permission from idn.custom_role_permissions"
                            + " where tenant_id = ? and role_id = ?",
                        String.class,
                        institutionId,
                        roleId))));
  }

  private boolean nameTaken(UUID institutionId, CustomRole role) {
    return !db.jdbc()
        .queryForList(
            "select role_id from idn.custom_roles"
                + " where tenant_id = ? and lower(name) = lower(?) and role_id <> ?",
            UUID.class,
            institutionId,
            role.name(),
            role.id())
        .isEmpty();
  }

  private void writePermissions(UUID institutionId, CustomRole role) {
    db.jdbc()
        .batchUpdate(
            "insert into idn.custom_role_permissions (tenant_id, role_id, permission)"
                + " values (?, ?, ?)",
            new TreeSet<>(role.permissions())
                .stream()
                    .map(permission -> new Object[] {institutionId, role.id(), permission})
                    .toList());
  }

  private void deletePermissions(UUID institutionId, UUID roleId) {
    db.jdbc()
        .update(
            "delete from idn.custom_role_permissions where tenant_id = ? and role_id = ?",
            institutionId,
            roleId);
  }

  @Override
  public List<CustomRole> findAll(UUID institutionId) {
    return db.run(
        institutionId,
        () -> {
          Map<UUID, String> names = new LinkedHashMap<>();
          db.jdbc()
              .query(
                  "select role_id, name from idn.custom_roles where tenant_id = ?"
                      + " order by lower(name), role_id",
                  row -> {
                    names.put(row.getObject(1, UUID.class), row.getString(2));
                  },
                  institutionId);
          Map<UUID, Set<String>> permissions = new LinkedHashMap<>();
          db.jdbc()
              .query(
                  "select role_id, permission from idn.custom_role_permissions"
                      + " where tenant_id = ?",
                  row -> {
                    permissions
                        .computeIfAbsent(row.getObject(1, UUID.class), id -> new TreeSet<>())
                        .add(row.getString(2));
                  },
                  institutionId);
          List<CustomRole> roles = new ArrayList<>();
          names.forEach(
              (id, name) ->
                  roles.add(new CustomRole(id, name, permissions.getOrDefault(id, Set.of()))));
          return roles;
        });
  }
}
