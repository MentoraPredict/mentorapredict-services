package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.out.session.SessionRevocationStorePort;
import ec.edu.mentora.idn.domain.session.SessionRevocation;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RevokeUserSessionsTest {
  private static final Instant NOW = Instant.parse("2026-12-02T10:15:30Z");

  private final SessionRevocationStorePort store = mock(SessionRevocationStorePort.class);
  private final ProviderSessions providers = mock(ProviderSessions.class);
  private final RevokeUserSessions revoke =
      new RevokeUserSessions(store, providers, Clock.fixed(NOW, ZoneOffset.UTC));
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();

  @Test
  void recordsTheRevocationBeforeClosingTheSessions() {
    List<String> calls = new ArrayList<>();
    when(store.revoke(institution, user, NOW))
        .thenAnswer(
            invocation -> {
              calls.add("record");
              return Optional.of(new SessionRevocation(NOW));
            });
    doAnswer(invocation -> calls.add("logout")).when(providers).endAll(institution, user);

    RevokeUserSessionsResult result = revoke.execute(institution, user);

    assertThat(result).isEqualTo(RevokeUserSessionsResult.revoked(NOW));
    assertThat(calls).containsExactly("record", "logout");
  }

  @Test
  void aUserOutsideTheInstitutionIsNotLoggedOut() {
    when(store.revoke(institution, user, NOW)).thenReturn(Optional.empty());

    assertThat(revoke.execute(institution, user).status()).isEqualTo(Status.USER_NOT_FOUND);
    verifyNoInteractions(providers);
  }

  @Test
  void aStorageFailureClosesNothing() {
    when(store.revoke(institution, user, NOW)).thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> revoke.execute(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(providers);
  }

  @Test
  void anIdentityProviderFailureIsNotReportedAsSuccess() {
    stored();
    doThrow(new ServiceUnavailableException("down")).when(providers).endAll(institution, user);

    assertThatThrownBy(() -> revoke.execute(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  private void stored() {
    when(store.revoke(institution, user, NOW)).thenReturn(Optional.of(new SessionRevocation(NOW)));
  }
}
