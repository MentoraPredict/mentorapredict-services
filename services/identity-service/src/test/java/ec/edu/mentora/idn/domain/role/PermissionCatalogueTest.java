package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.domain.role.CustomRole.PermissionCatalogue;

class PermissionCatalogueTest {
  private static final Path CONTRACT = Path.of("../../libs/contracts/identity/permissions-v1.md");
  private static final Pattern CODE = Pattern.compile("^[|] `([^`]+)` [|]", Pattern.MULTILINE);

  @Test
  void theCodeAndThePublishedContractListTheSamePermissions() throws IOException {
    Matcher row = CODE.matcher(Files.readString(CONTRACT));
    List<String> published = new ArrayList<>();
    while (row.find()) {
      published.add(row.group(1));
    }

    assertThat(PermissionCatalogue.all()).containsExactlyInAnyOrderElementsOf(published);
  }

  @Test
  void everyCodeFollowsTheServiceResourceActionForm() {
    assertThat(PermissionCatalogue.all()).allMatch(code -> code.matches("[a-z]+([.][a-z-]+){2}"));
  }

  @Test
  void tellsWhichCodesAreNotInTheCatalogue() {
    assertThat(
            PermissionCatalogue.unknown(List.of("idn.role.read", "zzz.x.y", "aaa.x.y", "zzz.x.y")))
        .containsExactly("aaa.x.y", "zzz.x.y");
    assertThat(PermissionCatalogue.contains("idn.role.read")).isTrue();
    assertThat(PermissionCatalogue.contains("IDN.ROLE.READ")).isFalse();
  }
}
