package ec.edu.mentora.idn.domain.role;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import ec.edu.mentora.idn.domain.role.CustomRole.SecondFactorRoles;

class SecondFactorRolesTest {

  @Test
  void administrationSupportAndPlatformNeedMoreThanAPassword() {
    assertThat(List.of("ADM", "PLT_ADMIN", "PLT_SUPPORT", "PLT_REGULATORY"))
        .allMatch(role -> SecondFactorRoles.anyAmong(List.of("DOC", role)));
  }

  @Test
  void theOtherRolesSignInWithAPassword() {
    assertThat(SecondFactorRoles.anyAmong(List.of("DOC", "EST", "REP"))).isFalse();
    assertThat(SecondFactorRoles.anyAmong(List.of())).isFalse();
  }
}
