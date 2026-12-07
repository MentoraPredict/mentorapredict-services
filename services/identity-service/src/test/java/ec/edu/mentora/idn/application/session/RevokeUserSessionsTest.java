package ec.edu.mentora.idn.application.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.out.session.SessionLogoutPort;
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
  private final SessionLogoutPort logout = mock(SessionLogoutPort.class);
  private final RevokeUserSessions revoke =
      new RevokeUserSessions(store, logout, Clock.fixed(NOW, ZoneOffset.UTC));
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();

  @Test
  void recordsTheRevocationBeforeClosingTheSessions() {
    when(store.hasProviderAccount(institution, user)).thenReturn(true);
    List<String> calls = new ArrayList<>();
    when(store.revoke(institution, user, NOW))
        .thenAnswer(
            invocation -> {
              calls.add("record");
              return Optional.of(new SessionRevocation(NOW));
            });
    doAnswer(invocation -> calls.add("logout")).when(logout).endSessions(user);

    RevokeUserSessionsResult result = revoke.execute(institution, user);

    assertThat(result).isEqualTo(RevokeUserSessionsResult.revoked(NOW));
    assertThat(calls).containsExactly("record", "logout");
  }

  @Test
  void aUserOutsideTheInstitutionIsNotLoggedOut() {
    when(store.revoke(institution, user, NOW)).thenReturn(Optional.empty());

    assertThat(revoke.execute(institution, user).status()).isEqualTo(Status.USER_NOT_FOUND);
    verifyNoInteractions(logout);
  }

  @Test
  void aStorageFailureClosesNothing() {
    when(store.revoke(institution, user, NOW)).thenThrow(new ServiceUnavailableException("down"));

    assertThatThrownBy(() -> revoke.execute(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
    verifyNoInteractions(logout);
  }

  @Test
  void anIdentityProviderFailureIsNotReportedAsSuccess() {
    stored();
    doThrow(new ServiceUnavailableException("down")).when(logout).endSessions(user);

    assertThatThrownBy(() -> revoke.execute(institution, user))
        .isInstanceOf(ServiceUnavailableException.class);
  }

  @Test
  void aUserWithOnlyALocalAccountHasNothingToCloseAtTheProvider() {
    when(store.revoke(institution, user, NOW)).thenReturn(Optional.of(new SessionRevocation(NOW)));

    assertThat(revoke.execute(institution, user)).isEqualTo(RevokeUserSessionsResult.revoked(NOW));
    verifyNoInteractions(logout);
  }

  private void stored() {
    when(store.hasProviderAccount(institution, user)).thenReturn(true);
    when(store.revoke(institution, user, NOW)).thenReturn(Optional.of(new SessionRevocation(NOW)));
  }
}
