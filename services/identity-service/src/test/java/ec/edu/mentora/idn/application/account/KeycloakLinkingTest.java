package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.LinkOutcome;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KeycloakLinkingTest {
  private final KeycloakAccountDirectoryPort directory = mock(KeycloakAccountDirectoryPort.class);
  private final KeycloakLinkStorePort links = mock(KeycloakLinkStorePort.class);
  private final RevokeUserSessionsUseCase sessions = mock(RevokeUserSessionsUseCase.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();

  private final LinkKeycloakAccount link = new LinkKeycloakAccount(directory, links, sessions);
  private final UnlinkKeycloakAccount unlink = new UnlinkKeycloakAccount(links, sessions);

  @BeforeEach
  void theAccountExists() {
    when(directory.find(institution, "new"))
        .thenReturn(Optional.of(new KeycloakAccount("new", "jperez", null, null, null)));
    when(links.subjectOf(institution, user)).thenReturn(Optional.empty());
    when(links.link(any(), any(), any(), any())).thenReturn(LinkOutcome.LINKED);
    when(sessions.execute(institution, user))
        .thenReturn(RevokeUserSessionsResult.revoked(Instant.EPOCH));
  }

  @Test
  void linksAnExistingAccount() {
    assertThat(link.execute(institution, user, "new", author)).isEqualTo(LinkOutcome.LINKED);

    verify(sessions, never()).execute(any(), any());
  }

  @Test
  void doesNotLinkAnAccountKeycloakDoesNotHave() {
    assertThat(link.execute(institution, user, "missing", author))
        .isEqualTo(LinkOutcome.ACCOUNT_NOT_FOUND);

    verify(links, never()).link(any(), any(), any(), any());
  }

  @Test
  void endsTheSessionsWhenTheLinkIsReplaced() {
    when(links.subjectOf(institution, user)).thenReturn(Optional.of("old"));

    link.execute(institution, user, "new", author);

    verify(sessions).execute(institution, user);
  }

  @Test
  void removesTheLinkBeforeEndingTheSessions() {
    when(links.subjectOf(institution, user)).thenReturn(Optional.of("old"));

    assertThat(unlink.execute(institution, user, author)).isTrue();

    var order = inOrder(links, sessions);
    order.verify(links).unlink(any(), any(), any());
    order.verify(sessions).execute(institution, user);
  }
}
