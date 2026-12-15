package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.role.BaseRolePermissions.Scope;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class PermissionCatalogueTest {
  private static final Path CONTRACT = Path.of("../../libs/contracts/identity/permissions-v2.md");
  private static final Pattern ROW =
      Pattern.compile(
          "^[|] `([^`]+)` [|] ([a-z,]+) [|] [^|]+ [|] (yes|no) [|]\\s*$", Pattern.MULTILINE);

  /** One row of the published table: permission, ceiling and whether a custom role may hold it. */
  private record Published(String code, String ceiling, boolean customRole) {}

  @Test
  void theCodeAndThePublishedContractListTheSamePermissions() throws IOException {
    assertThat(BaseRolePermissions.permissions())
        .containsExactlyInAnyOrderElementsOf(published().stream().map(Published::code).toList());
  }

  @Test
  void thePublishedCeilingIsTheWidestScopeOfTheBaseRoles() throws IOException {
    TreeMap<String, String> inCode = new TreeMap<>();
    TreeMap<String, String> inContract = new TreeMap<>();
    for (String code : BaseRolePermissions.permissions()) {
      inCode.put(code, ceilingOf(code));
    }
    for (Published row : published()) {
      inContract.put(row.code(), row.ceiling());
    }

    assertThat(inContract).isEqualTo(inCode);
  }

  @Test
  void aCustomRoleMayHoldExactlyWhatTheContractSays() throws IOException {
    List<String> forCustomRoles = new ArrayList<>();
    for (Published row : published()) {
      if (row.customRole()) {
        forCustomRoles.add(row.code());
      }
    }

    assertThat(PermissionCatalogue.all()).containsExactlyInAnyOrderElementsOf(forCustomRoles);
  }

  @Test
  void sensitiveDataIsOnlyForTheBaseRoleThatHoldsIt() {
    assertThat(PermissionCatalogue.contains("peo.person-sensitive.read")).isFalse();
    assertThat(PermissionCatalogue.contains("wel.case.create")).isFalse();
    assertThat(PermissionCatalogue.contains("wel.case-summary.read")).isTrue();
    assertThat(PermissionCatalogue.isBaseRoleOnly("wel.case.read")).isTrue();
    assertThat(PermissionCatalogue.isBaseRoleOnly("wel.case-summary.read")).isFalse();
  }

  @Test
  void everyCodeFollowsTheServiceResourceActionForm() {
    assertThat(BaseRolePermissions.permissions())
        .allMatch(code -> code.matches("[a-z]+([.][a-z-]+){2}"));
  }

  @Test
  void theCodesOfCatalogueV1ThatWereReplacedAreGone() {
    assertThat(PermissionCatalogue.unknown(List.of("idn.role.manage", "tnt.institution.read")))
        .containsExactly("idn.role.manage", "tnt.institution.read");
    assertThat(PermissionCatalogue.contains("ten.institution.read")).isTrue();
  }

  @Test
  void tellsWhichCodesAreNotInTheCatalogue() {
    assertThat(
            PermissionCatalogue.unknown(List.of("idn.role.read", "zzz.x.y", "aaa.x.y", "zzz.x.y")))
        .containsExactly("aaa.x.y", "zzz.x.y");
    assertThat(PermissionCatalogue.contains("idn.role.read")).isTrue();
    assertThat(PermissionCatalogue.contains("IDN.ROLE.READ")).isFalse();
  }

  private static String ceilingOf(String code) {
    List<String> letters = new ArrayList<>();
    for (Scope scope : BaseRolePermissions.ceiling(code)) {
      letters.add(String.valueOf(scope.code()));
    }
    return String.join(",", letters);
  }

  private static List<Published> published() throws IOException {
    Matcher row = ROW.matcher(Files.readString(CONTRACT));
    List<Published> published = new ArrayList<>();
    while (row.find()) {
      published.add(new Published(row.group(1), row.group(2), row.group(3).equals("yes")));
    }
    assertThat(published).isNotEmpty();
    return published;
  }
}
