package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.LinkFirstAdministratorUseCase;
import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.out.account.AdministratorStorePort;
import ec.edu.mentora.idn.application.port.out.history.HistoryStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.FirstLinkOutcome;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.idn.domain.account.LocalCredential.LocalAccount;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistoryAction;
import ec.edu.mentora.idn.domain.history.HistoryRecord.HistorySubject;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/** The author written in the history is the administrator itself: no person made the change. */
@UseCase
public final class LinkFirstAdministrator implements LinkFirstAdministratorUseCase {
  private final AdministratorStorePort administrators;
  private final KeycloakAccountDirectoryPort directory;
  private final KeycloakLinkUseCase links;
  private final HistoryStorePort history;

  public LinkFirstAdministrator(
      AdministratorStorePort administrators,
      KeycloakAccountDirectoryPort directory,
      KeycloakLinkUseCase links,
      HistoryStorePort history) {
    this.administrators = administrators;
    this.directory = directory;
    this.links = links;
    this.history = history;
  }

  @Override
  public FirstLinkOutcome execute(UUID institutionId, String username, String keycloakUsername) {
    Optional<LocalAccount> account = administrators.find(institutionId, username);
    if (account.isEmpty()) {
      return FirstLinkOutcome.PENDING;
    }
    UUID userId = account.get().userId();
    if (!administrators.isAdministrative(institutionId, userId)
        || linkedBefore(institutionId, userId)) {
      return FirstLinkOutcome.SETTLED;
    }
    // The search also matches emails; only the user name chosen by the installation counts.
    return directory.search(institutionId, keycloakUsername).stream()
        .filter(found -> found.username().equalsIgnoreCase(keycloakUsername))
        .findFirst()
        .map(found -> links.link(institutionId, userId, found.subject(), userId))
        .map(outcome -> outcome == LinkOutcome.LINKED)
        .map(linked -> linked ? FirstLinkOutcome.LINKED : FirstLinkOutcome.SETTLED)
        .orElse(FirstLinkOutcome.PENDING);
  }

  private boolean linkedBefore(UUID institutionId, UUID userId) {
    return history.latest(institutionId, HistorySubject.user(userId)).stream()
        .map(entry -> entry.content().action())
        .anyMatch(
            action ->
                action == HistoryAction.KEYCLOAK_ACCOUNT_LINKED
                    || action == HistoryAction.KEYCLOAK_ACCOUNT_UNLINKED);
  }
}
