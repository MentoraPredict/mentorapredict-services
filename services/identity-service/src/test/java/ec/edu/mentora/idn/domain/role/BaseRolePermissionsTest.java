package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Grant;
import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class BaseRolePermissionsTest {
  private static final Path MATRIX =
      Path.of("../../libs/contracts/identity/base-role-permissions-v1.md");
  private static final Pattern ROW =
      Pattern.compile("^[|] `([a-z]+[.][a-z-]+)`[^|]*[|](.*)[|]\\s*$", Pattern.MULTILINE);
  private static final Map<Character, String> ACTIONS =
      Map.of(
          'R', "read",
          'C', "create",
          'U', "update",
          'D', "delete",
          'A', "approve",
          'V', "revoke");
  private static final String NO_ACCESS = "—";
  private static final String DOT = "·";

  @Test
  void everyBaseRoleHasWhatThePublishedMatrixGivesIt() throws IOException {
    Map<BaseRole, Set<String>> published = published();

    for (BaseRole role : BaseRole.values()) {
      assertThat(pairs(BaseRolePermissions.of(role)))
          .as(role.name())
          .containsExactlyInAnyOrderElementsOf(published.get(role));
    }
  }

  @Test
  void nobodyDeletesGradesAttendanceOrAuditRecords() {
    assertThat(BaseRolePermissions.permissions())
        .doesNotContain(
            "grd.grade.delete",
            "att.attendance.delete",
            "att.justification.delete",
            "aud.log.create",
            "aud.log.update",
            "aud.log.delete");
  }

  @Test
  void onlyTheCounsellorHoldsSensitiveData() {
    for (BaseRole role : BaseRole.values()) {
      if (role == BaseRole.DEC) {
        continue;
      }
      assertThat(permissionsOf(role))
          .as(role.name())
          .noneMatch(
              code -> code.startsWith("peo.person-sensitive.") || code.startsWith("wel.case."));
    }
    assertThat(permissionsOf(BaseRole.DEC)).contains("peo.person-sensitive.read", "wel.case.read");
  }

  @Test
  void theAdministratorOnlyConfiguresGradesAndAttendance() {
    assertThat(permissionsOf(BaseRole.ADM))
        .filteredOn(code -> code.startsWith("grd.") || code.startsWith("att."))
        .isNotEmpty()
        .allMatch(code -> code.contains(".config."));
  }

  @Test
  void everyRoleReadsAndUpdatesItsOwnProfile() {
    for (BaseRole role : BaseRole.values()) {
      assertThat(BaseRolePermissions.of(role))
          .as(role.name())
          .contains(
              new Grant("idn.profile.read", Set.of(Scope.OWN)),
              new Grant("idn.profile.update", Set.of(Scope.OWN)));
    }
  }

  @Test
  void everyBaseRoleHasTheBaselineOfEveryMember() {
    List<Grant> baseline = BaseRolePermissions.baseline();

    assertThat(baseline)
        .extracting(Grant::permission)
        .containsExactly(
            "dcm.comment.create",
            "dcm.content.read",
            "idn.profile.read",
            "idn.profile.update",
            "ten.module.read");
    for (BaseRole role : BaseRole.values()) {
      assertThat(BaseRolePermissions.of(role)).as(role.name()).containsAll(baseline);
    }
  }

  @Test
  void aUserWithSeveralRolesJoinsTheirScopesAndOtherCodesAddNothing() {
    List<Grant> grants =
        BaseRolePermissions.of(List.of("DOC", "REP", "CUSTOM:" + UUID.randomUUID()));
    Set<Scope> gradeScopes = Set.of(Scope.CLASSES, Scope.TUTORED, Scope.REPRESENTED);

    assertThat(grants).contains(new Grant("grd.grade.read", gradeScopes));
    assertThat(BaseRolePermissions.of(List.of("PLT_ADMIN", "CUSTOM:x", "INSTITUTION_MEMBER")))
        .isEmpty();
  }

  @Test
  void theCeilingOfAPermissionIsTheWidestScopeAnyBaseRoleHas() {
    assertThat(BaseRolePermissions.ceiling("grd.grade.update")).containsExactly(Scope.CLASSES);
    assertThat(BaseRolePermissions.ceiling("grd.grade.read"))
        .contains(Scope.INSTITUTION, Scope.CLASSES, Scope.OWN);
    assertThat(BaseRolePermissions.ceiling("zzz.x.y")).isEmpty();
  }

  @Test
  void aGrantNeedsAtLeastOneScope() {
    assertThatThrownBy(() -> new Grant("grd.grade.read", Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private static Set<String> permissionsOf(BaseRole role) {
    Set<String> codes = new HashSet<>();
    for (Grant grant : BaseRolePermissions.of(role)) {
      codes.add(grant.permission());
    }
    return codes;
  }

  private static Set<String> pairs(List<Grant> grants) {
    Set<String> pairs = new HashSet<>();
    for (Grant grant : grants) {
      for (Scope scope : grant.scopes()) {
        pairs.add(grant.permission() + ":" + scope.code());
      }
    }
    return pairs;
  }

  /** Reads the matrix tables of the contract: one row per resource, one cell per base role. */
  private static Map<BaseRole, Set<String>> published() throws IOException {
    BaseRole[] roles = BaseRole.values();
    Map<BaseRole, Set<String>> byRole = new EnumMap<>(BaseRole.class);
    for (BaseRole role : roles) {
      byRole.put(role, new HashSet<>());
    }
    Matcher row = ROW.matcher(Files.readString(MATRIX));
    int rows = 0;
    while (row.find()) {
      rows++;
      String[] cells = row.group(2).split("[|]", -1);
      assertThat(cells).as(row.group(1)).hasSize(roles.length);
      for (int i = 0; i < roles.length; i++) {
        addCell(byRole.get(roles[i]), row.group(1), cells[i].strip());
      }
    }
    assertThat(rows).isGreaterThan(50);
    return byRole;
  }

  private static void addCell(Set<String> into, String resource, String cell) {
    if (cell.equals(NO_ACCESS)) {
      return;
    }
    for (String group : cell.split(" ", -1)) {
      String[] parts = group.split(DOT, -1);
      for (char letter : parts[0].toCharArray()) {
        for (String scope : parts[1].split(",", -1)) {
          into.add(resource + "." + ACTIONS.get(letter) + ":" + scope);
        }
      }
    }
  }
}
