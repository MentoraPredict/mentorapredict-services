package ec.edu.mentora.idn.application;

import static ec.edu.mentora.idn.domain.AccessMethodType.ACTIVE_DIRECTORY;
import static ec.edu.mentora.idn.domain.AccessMethodType.FEDERATION;
import static ec.edu.mentora.idn.domain.AccessMethodType.OWN_ACCOUNTS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.AccessMethodView;
import ec.edu.mentora.idn.application.port.in.ReadAccessMethodsUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ListLoginMethodsTest {
  private final UUID institution = UUID.randomUUID();
  private final ReadAccessMethodsUseCase methods = mock(ReadAccessMethodsUseCase.class);
  private final ListLoginMethods useCase = new ListLoginMethods(methods);

  @Test
  void offersBothActiveMethodsInTheConfiguredOrder() {
    when(methods.execute(institution))
        .thenReturn(
            List.of(
                new AccessMethodView(ACTIVE_DIRECTORY, true, true),
                new AccessMethodView(OWN_ACCOUNTS, true, true),
                new AccessMethodView(FEDERATION, false, true)));

    assertThat(useCase.execute(institution)).containsExactly(ACTIVE_DIRECTORY, OWN_ACCOUNTS);
  }

  @Test
  void leavesOutAnEnabledMethodThatNoLongerWorks() {
    when(methods.execute(institution))
        .thenReturn(
            List.of(
                new AccessMethodView(ACTIVE_DIRECTORY, true, false),
                new AccessMethodView(OWN_ACCOUNTS, true, true),
                new AccessMethodView(FEDERATION, false, true)));

    assertThat(useCase.execute(institution)).containsExactly(OWN_ACCOUNTS);
  }

  @Test
  void fallsBackToTheOwnAccountsWhenNothingWorks() {
    when(methods.execute(institution))
        .thenReturn(
            List.of(
                new AccessMethodView(ACTIVE_DIRECTORY, true, false),
                new AccessMethodView(OWN_ACCOUNTS, false, true),
                new AccessMethodView(FEDERATION, false, true)));

    assertThat(useCase.execute(institution)).containsExactly(OWN_ACCOUNTS);
  }

  @Test
  void aStorageFailureIsNotHidden() {
    when(methods.execute(institution)).thenThrow(new IllegalStateException());

    assertThatThrownBy(() -> useCase.execute(institution))
        .isInstanceOf(IllegalStateException.class);
  }
}
