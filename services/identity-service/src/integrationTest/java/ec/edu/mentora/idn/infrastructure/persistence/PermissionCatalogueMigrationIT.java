package ec.edu.mentora.idn.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.role.CustomRole;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Verifies that custom roles made with the codes of catalogue v1 can still be read. */
class PermissionCatalogueMigrationIT {
  private static final InvitationDatabase DATABASE = new InvitationDatabase();

  @BeforeAll
  static void startBeforeTheCatalogueChange() {
    DATABASE.startAt("22");
  }

  @AfterAll
  static void stopDatabase() {
    DATABASE.close();
  }

  @Test
  void theCodesOfCatalogueV1BecomeTheCodesOfV2InEveryInstitution() {
    UUID first = UUID.randomUUID();
    UUID second = UUID.randomUUID();
    seedRole(
        first,
        "Coordinator",
        "idn.role.manage",
        "grd.grade.record",
        "grd.grade.read",
        "tnt.institution.manage");
    seedRole(second, "Clerk", "att.attendance.record", "tnt.institution.read");

    DATABASE.migrateTo("latest");

    assertThat(permissionsOf(first))
        .containsExactlyInAnyOrder(
            "idn.role.create",
            "idn.role.update",
            "idn.role.delete",
            "grd.grade.create",
            "grd.grade.update",
            "grd.grade.read",
            "ten.institution.update");
    assertThat(permissionsOf(second))
        .containsExactlyInAnyOrder(
            "att.attendance.create", "att.attendance.update", "ten.institution.read");
  }

  private static void seedRole(UUID institution, String name, String... permissions) {
    UUID role = UUID.randomUUID();
    InstitutionJdbc db = DATABASE.jdbc();
    TenantContext.set(institution);
    try {
      db.run(
          institution,
          () -> {
            db.jdbc()
                .update(
                    "insert into idn.custom_roles (tenant_id, role_id, name) values (?, ?, ?)",
                    institution,
                    role,
                    name);
            for (String permission : permissions) {
              db.jdbc()
                  .update(
                      "insert into idn.custom_role_permissions (tenant_id, role_id, permission)"
                          + " values (?, ?, ?)",
                      institution,
                      role,
                      permission);
            }
            return true;
          });
    } finally {
      TenantContext.clear();
    }
  }

  private static List<String> permissionsOf(UUID institution) {
    TenantContext.set(institution);
    try {
      List<CustomRole> roles = customRoleStore().findAll(institution);
      assertThat(roles).hasSize(1);
      return List.copyOf(roles.get(0).permissions());
    } finally {
      TenantContext.clear();
    }
  }

  /** One connection for the change and its announcement, as in the service. */
  private static JdbcCustomRoleStore customRoleStore() {
    InstitutionJdbc db = DATABASE.jdbc();
    return new JdbcCustomRoleStore(db, new PermissionChangeStatements(db));
  }
}
