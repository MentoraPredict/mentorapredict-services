package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CustomRoleTest {
  private static final Set<String> READ = Set.of("grd.grade.read");
  private final UUID id = UUID.randomUUID();

  @Test
  void aRoleKeepsItsStableIdentifierInTheTokenValue() {
    CustomRole role = new CustomRole(id, "  Area coordinator ", READ);

    assertThat(role.name()).isEqualTo("Area coordinator");
    assertThat(role.tokenValue()).isEqualTo("CUSTOM:" + id);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "tab\there", "line\nbreak"})
  void aBlankOrControlNameIsRejected(String name) {
    assertThatThrownBy(() -> new CustomRole(id, name, READ))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aNameLongerThanTheLimitIsRejected() {
    String tooLong = "x".repeat(CustomRole.MAX_NAME_LENGTH + 1);

    assertThatThrownBy(() -> new CustomRole(id, tooLong, READ))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new CustomRole(id, "x".repeat(CustomRole.MAX_NAME_LENGTH), READ)).isNotNull();
  }

  @Test
  void aRoleNeedsPermissionsAndAllOfThemInTheCatalogue() {
    assertThatThrownBy(() -> new CustomRole(id, "Role", Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CustomRole(id, "Role", Set.of("grd.grade.read", "root.all.do")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void thePermissionsCannotBeChangedAfterwards() {
    Set<String> source = new HashSet<>(READ);
    CustomRole role = new CustomRole(id, "Role", source);
    source.add("grd.grade.record");

    assertThat(role.permissions()).containsExactly("grd.grade.read");
    assertThatThrownBy(() -> role.permissions().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
