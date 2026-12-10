package ec.edu.mentora.idn.domain.access;

import static ec.edu.mentora.idn.domain.access.ProviderKind.LOCAL;
import static ec.edu.mentora.idn.domain.access.ProviderKind.OIDC;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ec.edu.mentora.idn.domain.access.AccessProviders.ProviderSetting;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.AccessProviders.AccessMode;

class LocalAccountsModeTest {
  private final AccessProvider local = new AccessProvider(UUID.randomUUID(), LOCAL, "Local", true);
  private final AccessProvider google =
      new AccessProvider(UUID.randomUUID(), OIDC, "Google", false);
  private final AccessProviders onlyLocal = new AccessProviders(List.of(local, google));

  @ParameterizedTest
  @CsvSource({"true, false, PROPIO", "false, true, FEDERADO", "true, true, MIXTO"})
  void theModeFollowsFromWhatIsOffered(boolean offersLocal, boolean offersOther, AccessMode mode) {
    assertThat(
            AccessMode.of(List.of(local.withEnabled(offersLocal), google.withEnabled(offersOther))))
        .isEqualTo(mode);
  }

  @Test
  void offeringAnotherProviderTurnsTheLocalAccountsOff() {
    assertThat(apply(onlyLocal, true, true, false))
        .containsExactly(local.withEnabled(false), google.withEnabled(true));
  }

  @Test
  void anInstitutionMayKeepBoth() {
    assertThat(apply(onlyLocal, true, true, true)).containsExactly(local, google.withEnabled(true));
  }

  @Test
  void savingAgainWhatIsAlreadyOfferedKeepsBoth() {
    AccessProviders both = new AccessProviders(List.of(local, google.withEnabled(true)));

    assertThat(apply(both, true, true, false)).containsExactly(local, google.withEnabled(true));
  }

  @Test
  void theLocalAccountsCanBeOfferedAgainNextToTheOthers() {
    AccessProviders federated =
        new AccessProviders(List.of(local.withEnabled(false), google.withEnabled(true)));

    assertThat(apply(federated, true, true, false))
        .containsExactly(local, google.withEnabled(true));
  }

  private List<AccessProvider> apply(
      AccessProviders current, boolean offersLocal, boolean offersOther, boolean keepLocal) {
    List<ProviderSetting> settings =
        List.of(
            new ProviderSetting(local.id(), offersLocal),
            new ProviderSetting(google.id(), offersOther));
    return current.apply(new AccessProviderChange(settings, keepLocal)).orElseThrow().providers();
  }
}
