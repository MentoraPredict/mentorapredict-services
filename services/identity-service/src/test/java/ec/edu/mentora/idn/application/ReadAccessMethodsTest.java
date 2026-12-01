package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.domain.AccessMethodType.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.AccessMethodType.FEDERATION;
import static ec.edu.mentora.idn.domain.AccessMethodType.OWN_ACCOUNTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReadAccessMethodsTest {
  private final UUID institution = UUID.randomUUID();
  private final AccessMethodStore store = mock(AccessMethodStore.class);
  private final AccessMethodAvailabilityPort availability =
      mock(AccessMethodAvailabilityPort.class);
  private final ReadAccessMethods useCase = new ReadAccessMethods(store, availability);

  @Test
  void anInstitutionWithoutConfigurationOffersOnlyItsOwnAccounts() {
    when(store.find(institution)).thenReturn(Optional.empty());
    when(availability.isAvailable(institution, OWN_ACCOUNTS)).thenReturn(true);

    assertThat(useCase.execute(institution))
        .containsExactly(
            new AccessMethodView(OWN_ACCOUNTS, true, true),
            new AccessMethodView(FEDERATION, false, false),
            new AccessMethodView(ACTIVE_DIRECTORY, false, false));
  }

  @Test
  void showsTheSavedOrderTogetherWithWhatIsAvailable() {
    when(store.find(institution))
        .thenReturn(
            Optional.of(
                new AccessMethods(
                    List.of(
                        new AccessMethodSetting(ACTIVE_DIRECTORY, true),
                        new AccessMethodSetting(OWN_ACCOUNTS, true),
                        new AccessMethodSetting(FEDERATION, false)))));
    when(availability.isAvailable(institution, ACTIVE_DIRECTORY)).thenReturn(true);
    when(availability.isAvailable(institution, OWN_ACCOUNTS)).thenReturn(true);

    assertThat(useCase.execute(institution))
        .containsExactly(
            new AccessMethodView(ACTIVE_DIRECTORY, true, true),
            new AccessMethodView(OWN_ACCOUNTS, true, true),
            new AccessMethodView(FEDERATION, false, false));
  }

  @Test
  void aStorageFailureIsNotHidden() {
    when(store.find(institution)).thenThrow(new IllegalStateException());

    assertThatThrownBy(() -> useCase.execute(institution))
        .isInstanceOf(IllegalStateException.class);
  }
}
