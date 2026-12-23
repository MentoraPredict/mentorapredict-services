package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase.FoundKeycloakAccount;
import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase.UserKeycloakLink;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** What the links between users and Keycloak accounts show, and when there is nothing to do. */
class KeycloakLinkQueriesTest {
  private final KeycloakAccountDirectoryPort directory = mock(KeycloakAccountDirectoryPort.class);
  private final KeycloakLinkStorePort links = mock(KeycloakLinkStorePort.class);
  private final SessionRevocationUseCase sessions = mock(SessionRevocationUseCase.class);
  private final ManageKeycloakLinks useCase =
      new ManageKeycloakLinks(directory, links, mock(UserIdentityStorePort.class), sessions);
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final KeycloakAccount account =
      new KeycloakAccount("subject", "jperez", null, null, null);

  @Test
  void aSearchTellsWhoHoldsEachAccountFound() {
    when(directory.search(institution, "jper")).thenReturn(List.of(account));
    when(links.userOf(institution, "subject")).thenReturn(Optional.of(user));

    assertThat(useCase.search(institution, "  jper "))
        .containsExactly(new FoundKeycloakAccount(account, user));
  }

  @Test
  void aLinkStaysVisibleWhenItsAccountIsGoneFromKeycloak() {
    when(links.subjectOf(institution, user)).thenReturn(Optional.of("subject"));
    when(directory.find(institution, "subject")).thenReturn(Optional.empty());

    assertThat(useCase.linkOf(institution, user)).contains(new UserKeycloakLink("subject", null));
  }

  @Test
  void theUserOfANameIsTheOneTheStoreKnows() {
    when(links.userNamed(institution, "jperez")).thenReturn(Optional.of(user));

    assertThat(useCase.userNamed(institution, "jperez")).contains(user);
  }

  @Test
  void linkingTheSameAccountAgainChangesNothing() {
    when(directory.find(institution, "subject")).thenReturn(Optional.of(account));
    when(links.subjectOf(institution, user)).thenReturn(Optional.of("subject"));

    assertThat(useCase.link(institution, user, "subject", UUID.randomUUID()).name())
        .isEqualTo("LINKED");
    verify(links, never()).link(any(), any(), any(), any());
    verify(sessions, never()).revoke(any(), any());
  }

  @Test
  void unlinkingAUserWithoutALinkStillEndsTheSessions() {
    when(links.subjectOf(institution, user)).thenReturn(Optional.empty());
    when(sessions.revoke(institution, user))
        .thenReturn(RevokeUserSessionsResult.revoked(Instant.EPOCH));

    assertThat(useCase.unlink(institution, user, UUID.randomUUID())).isTrue();
    verify(links, never()).unlink(any(), any(), any());
  }
}
