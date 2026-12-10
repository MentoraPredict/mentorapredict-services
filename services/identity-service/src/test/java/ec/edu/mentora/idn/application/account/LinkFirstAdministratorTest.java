package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.history.HistoryStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.FirstLinkOutcome;
import ec.edu.mentora.idn.domain.account.KeycloakAccount;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAction;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAuthor;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryContent;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryEntry;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LinkFirstAdministratorTest {
  private final AdministratorStorePort administrators = mock(AdministratorStorePort.class);
  private final KeycloakAccountDirectoryPort directory = mock(KeycloakAccountDirectoryPort.class);
  private final KeycloakLinkUseCase links = mock(KeycloakLinkUseCase.class);
  private final HistoryStorePort history = mock(HistoryStorePort.class);
  private final UUID institution = UUID.randomUUID();
  private final UUID user = UUID.randomUUID();

  private final LinkFirstAdministrator first =
      new LinkFirstAdministrator(administrators, directory, links, history);

  @BeforeEach
  void anAdministratorWithAnAccountInKeycloak() {
    when(administrators.find(institution, "admin"))
        .thenReturn(Optional.of(new LocalAccount(user, "admin", true)));
    when(administrators.isAdministrative(institution, user)).thenReturn(true);
    when(directory.search(institution, "admin"))
        .thenReturn(List.of(new KeycloakAccount("subject", "admin", null, null, null)));
    when(links.link(institution, user, "subject", user)).thenReturn(LinkOutcome.LINKED);
  }

  @Test
  void linksTheAccountWithThatUserName() {
    assertThat(run()).isEqualTo(FirstLinkOutcome.LINKED);
  }

  @Test
  void waitsWhileKeycloakDoesNotHaveTheAccount() {
    when(directory.search(institution, "admin"))
        .thenReturn(List.of(new KeycloakAccount("other", "someone", "admin", null, null)));

    assertThat(run()).isEqualTo(FirstLinkOutcome.PENDING);
    verify(links, never()).link(any(), any(), any(), any());
  }

  @Test
  void neverLinksTheAccountOfAPerson() {
    when(administrators.isAdministrative(institution, user)).thenReturn(false);

    assertThat(run()).isEqualTo(FirstLinkOutcome.SETTLED);
    verify(links, never()).link(any(), any(), any(), any());
  }

  @Test
  void keepsALinkThatSomebodyRemoved() {
    var unlinked = new HistoryContent(HistoryAction.KEYCLOAK_ACCOUNT_UNLINKED, List.of(), null);
    var removed =
        new HistoryEntry(UUID.randomUUID(), Instant.EPOCH, new HistoryAuthor(user, null), unlinked);
    when(history.latest(institution, HistorySubject.user(user))).thenReturn(List.of(removed));

    assertThat(run()).isEqualTo(FirstLinkOutcome.SETTLED);
    verify(links, never()).link(any(), any(), any(), any());
  }

  private FirstLinkOutcome run() {
    return first.execute(institution, "admin", "admin");
  }
}
