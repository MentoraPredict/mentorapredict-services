package ec.edu.mentora.idn.infrastructure.persistence;

import ec.edu.mentora.idn.application.port.out.role.CustomRoleStorePort;
import ec.edu.mentora.idn.domain.role.CustomRole;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Custom roles in PostgreSQL, isolated by row-level security. */
@Component
final class JdbcCustomRoleStore implements CustomRoleStorePort {
  private final InstitutionJdbc db;

  JdbcCustomRoleStore(InstitutionJdbc db) {
    this.db = db;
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
          db.jdbc()
              .batchUpdate(
                  "insert into idn.custom_role_permissions (tenant_id, role_id, permission)"
                      + " values (?, ?, ?)",
                  new TreeSet<>(role.permissions())
                      .stream()
                          .map(permission -> new Object[] {institutionId, role.id(), permission})
                          .toList());
          return true;
        });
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
