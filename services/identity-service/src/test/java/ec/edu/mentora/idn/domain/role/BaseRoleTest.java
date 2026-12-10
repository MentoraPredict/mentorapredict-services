package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;

import ec.edu.mentora.idn.domain.role.CustomRole.BaseRole;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BaseRoleTest {
  private static final Path CONTRACT = Path.of("../../libs/contracts/identity/roles-v1.md");
  private static final Pattern ROW =
      Pattern.compile("^[|] Institution [|] `([A-Z]+)` [|]", Pattern.MULTILINE);

  @Test
  void theCodeAndThePublishedContractListTheSameInstitutionRoles() throws IOException {
    Matcher row = ROW.matcher(Files.readString(CONTRACT));
    List<String> published = new ArrayList<>();
    while (row.find()) {
      published.add(row.group(1));
    }

    assertThat(Arrays.stream(BaseRole.values()).map(BaseRole::name))
        .containsExactlyInAnyOrderElementsOf(published);
  }

  @Test
  void aCustomRoleOfTheInstitutionCanBeAssigned() {
    CustomRole tutor = new CustomRole(UUID.randomUUID(), "Tutor", Set.of("idn.role.read"));

    assertThat(BaseRole.isAssignable("DOC", List.of())).isTrue();
    assertThat(BaseRole.isAssignable(tutor.tokenValue(), List.of(tutor))).isTrue();
    assertThat(BaseRole.isAssignable(tutor.tokenValue(), List.of())).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"PLT_ADMIN", "doc", "TUT", "", "CUSTOM:"})
  void anythingElseCannot(String code) {
    assertThat(BaseRole.isAssignable(code, List.of())).isFalse();
  }
}
