package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.INVALID;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.LAST_ACTIVE_METHOD;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.METHOD_UNAVAILABLE;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.SAVED;
import static ec.edu.mentora.idn.application.port.in.ConfigureAccessMethodsResult.Status.UNAVAILABLE;
import static ec.edu.mentora.idn.domain.AccessMethodType.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.AccessMethodType.FEDERATION;
import static ec.edu.mentora.idn.domain.AccessMethodType.OWN_ACCOUNTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.application.port.out.AccessMethodStore;
import ec.edu.mentora.idn.domain.AccessMethodSetting;
import ec.edu.mentora.idn.domain.AccessMethods;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConfigureAccessMethodsTest {
  private final UUID institution = UUID.randomUUID();
  private final AccessMethodStore store = mock(AccessMethodStore.class);
  private final AccessMethodAvailabilityPort availability =
      mock(AccessMethodAvailabilityPort.class);
  private final ConfigureAccessMethods useCase = new ConfigureAccessMethods(store, availability);

  @BeforeEach
  void everyMethodIsAvailableAndTheStoreRunsItsCallbacks() {
    when(availability.isAvailable(eq(institution), any())).thenReturn(true);
    when(store.inTransaction(eq(institution), any()))
        .thenAnswer(call -> call.<Supplier<?>>getArgument(1).get());
  }

  @Test
  void savesTwoEnabledMethodsInTheRequestedOrder() {
    List<AccessMethodSetting> requested =
        List.of(
            new AccessMethodSetting(ACTIVE_DIRECTORY, true),
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false));

    assertThat(useCase.execute(institution, requested).status()).isEqualTo(SAVED);

    verify(store).save(institution, new AccessMethods(requested));
  }

  @Test
  void theLastActiveMethodCannotBeDisabled() {
    List<AccessMethodSetting> allOff =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, false),
            new AccessMethodSetting(FEDERATION, false),
            new AccessMethodSetting(ACTIVE_DIRECTORY, false));

    assertThat(useCase.execute(institution, allOff).status()).isEqualTo(LAST_ACTIVE_METHOD);

    verify(store, never()).save(any(), any());
  }

  @Test
  void aMethodThatIsNotAvailableCannotBeEnabled() {
    when(availability.isAvailable(institution, ACTIVE_DIRECTORY)).thenReturn(false);
    List<AccessMethodSetting> requested =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false),
            new AccessMethodSetting(ACTIVE_DIRECTORY, true));

    assertThat(useCase.execute(institution, requested).status()).isEqualTo(METHOD_UNAVAILABLE);

    verify(store, never()).save(any(), any());
  }

  @Test
  void aMethodThatIsNotAvailableMayStayDisabled() {
    when(availability.isAvailable(institution, ACTIVE_DIRECTORY)).thenReturn(false);
    List<AccessMethodSetting> requested =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false),
            new AccessMethodSetting(ACTIVE_DIRECTORY, false));

    assertThat(useCase.execute(institution, requested).status()).isEqualTo(SAVED);
  }

  @Test
  void aListThatRepeatsOrOmitsAMethodIsInvalidAndTouchesNothing() {
    List<AccessMethodSetting> repeated =
        List.of(
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(OWN_ACCOUNTS, true),
            new AccessMethodSetting(FEDERATION, false));
    List<AccessMethodSetting> incomplete = List.of(new AccessMethodSetting(OWN_ACCOUNTS, true));

    assertThat(useCase.execute(institution, repeated).status()).isEqualTo(INVALID);
    assertThat(useCase.execute(institution, incomplete).status()).isEqualTo(INVALID);

    verifyNoInteractions(store);
  }

  @Test
  void reportsWhenTheStorageIsDown() {
    when(store.inTransaction(eq(institution), any())).thenThrow(new IllegalStateException());

    assertThat(useCase.execute(institution, AccessMethods.initial().settings()).status())
        .isEqualTo(UNAVAILABLE);
  }
}
