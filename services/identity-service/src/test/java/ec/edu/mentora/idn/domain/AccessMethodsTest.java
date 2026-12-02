package ec.edu.mentora.idn.domain;

import static ec.edu.mentora.idn.domain.AccessMethodType.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.AccessMethodType.FEDERATION;
import static ec.edu.mentora.idn.domain.AccessMethodType.OWN_ACCOUNTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AccessMethodsTest {
  @Test
  void anInstitutionStartsWithOnlyItsOwnAccounts() {
    AccessMethods initial = AccessMethods.initial();

    assertThat(initial.settings())
        .containsExactly(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false),
            new AccessMethodSetting(ACTIVE_DIRECTORY, false));
    assertThat(initial.hasActiveMethod()).isTrue();
  }

  @Test
  void keepsTheOrderOfTheList() {
    AccessMethods methods =
        new AccessMethods(
            List.of(
                new AccessMethodSetting(ACTIVE_DIRECTORY, true),
                new AccessMethodSetting(OWN_ACCOUNTS, true),
                new AccessMethodSetting(FEDERATION, false)));

    assertThat(methods.settings())
        .extracting(AccessMethodSetting::type)
        .containsExactly(ACTIVE_DIRECTORY, OWN_ACCOUNTS, FEDERATION);
  }

  @Test
  void aMethodCannotBeListedTwice() {
    List<AccessMethodSetting> repeated =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(OWN_ACCOUNTS, false),
            new AccessMethodSetting(FEDERATION, false));

    assertThatThrownBy(() -> new AccessMethods(repeated))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("OWN_ACCOUNTS");
  }

  @Test
  void everyMethodMustBeListed() {
    List<AccessMethodSetting> incomplete =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false));

    assertThatThrownBy(() -> new AccessMethods(incomplete))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new AccessMethods(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void tellsWhetherAnyMethodIsEnabled() {
    AccessMethods none =
        new AccessMethods(
            List.of(
                new AccessMethodSetting(OWN_ACCOUNTS, false),
                new AccessMethodSetting(FEDERATION, false),
                new AccessMethodSetting(ACTIVE_DIRECTORY, false)));

    assertThat(none.hasActiveMethod()).isFalse();
  }

  @Test
  void theListCannotBeChangedAfterwards() {
    List<AccessMethodSetting> source = new ArrayList<>(AccessMethods.initial().settings());
    AccessMethods methods = new AccessMethods(source);
    source.clear();

    assertThat(methods.settings()).hasSize(3);
    assertThatThrownBy(() -> methods.settings().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
