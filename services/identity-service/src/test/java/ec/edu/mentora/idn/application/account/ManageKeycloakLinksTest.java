package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@SuppressWarnings("java:S2187") // Its tests are in the @Nested classes.
class ManageKeycloakLinksTest {

  private final KeycloakAccountDirectoryPort directory = mock(KeycloakAccountDirectoryPort.class);
  private final KeycloakLinkStorePort links = mock(KeycloakLinkStorePort.class);
  private final UserIdentityStorePort identities = mock(UserIdentityStorePort.class);
  private final SessionRevocationUseCase sessions = mock(SessionRevocationUseCase.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final ManageKeycloakLinks keycloakLinks =
      new ManageKeycloakLinks(directory, links, identities, sessions);

  @Nested
  class Linking {

    @BeforeEach
    void theAccountExists() {
      when(directory.find(institution, "new"))
          .thenReturn(Optional.of(new KeycloakAccount("new", "jperez", null, null, null)));
      when(links.subjectOf(institution, user)).thenReturn(Optional.empty());
      when(links.link(any(), any(), any(), any())).thenReturn(LinkOutcome.LINKED);
      when(sessions.revoke(institution, user))
          .thenReturn(RevokeUserSessionsResult.revoked(Instant.EPOCH));
    }

    @Test
    void linksAnExistingAccount() {
      assertThat(keycloakLinks.link(institution, user, "new", author))
          .isEqualTo(LinkOutcome.LINKED);
      verify(sessions, never()).revoke(any(), any());
    }

    @Test
    void doesNotLinkAnAccountKeycloakDoesNotHave() {
      assertThat(keycloakLinks.link(institution, user, "missing", author))
          .isEqualTo(LinkOutcome.ACCOUNT_NOT_FOUND);
      verify(links, never()).link(any(), any(), any(), any());
    }

    @Test
    void endsTheSessionsWhenTheLinkIsReplaced() {
      when(links.subjectOf(institution, user)).thenReturn(Optional.of("old"));

      keycloakLinks.link(institution, user, "new", author);

      verify(sessions).revoke(institution, user);
    }

    @Test
    void removesTheLinkBeforeEndingTheSessions() {
      when(links.subjectOf(institution, user)).thenReturn(Optional.of("old"));

      assertThat(keycloakLinks.unlink(institution, user, author)).isTrue();

      var order = inOrder(links, sessions);
      order.verify(links).unlink(any(), any(), any());
      order.verify(sessions).revoke(institution, user);
    }
  }

  @Nested
  class ResolvingAnIdentity {

    private final ExternalIdentity linked = new ExternalIdentity(UUID.randomUUID(), "subject-1");

    @BeforeEach
    void link() {
      when(identities.findUser(institution, linked)).thenReturn(Optional.of(user));
    }

    @Test
    void findsTheUserOfALinkedIdentity() {
      assertThat(keycloakLinks.resolve(institution, linked)).contains(user);
    }

    @Test
    void anIdentityNobodyLinkedHasNoUser() {
      assertThat(
              keycloakLinks.resolve(
                  institution, new ExternalIdentity(linked.providerId(), "other")))
          .isEmpty();
      assertThat(
              keycloakLinks.resolve(
                  institution, new ExternalIdentity(UUID.randomUUID(), "subject-1")))
          .isEmpty();
      assertThat(keycloakLinks.resolve(UUID.randomUUID(), linked)).isEmpty();
    }

    @Test
    void aStorageFailureIsNotMistakenForAnUnknownIdentity() {
      when(identities.findUser(institution, linked))
          .thenThrow(new ServiceUnavailableException("down"));

      assertThatThrownBy(() -> keycloakLinks.resolve(institution, linked))
          .isInstanceOf(ServiceUnavailableException.class);
    }
  }
}
