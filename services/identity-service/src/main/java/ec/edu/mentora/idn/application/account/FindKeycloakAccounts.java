package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.FindKeycloakAccountsUseCase;
import ec.edu.mentora.idn.application.port.in.account.FoundKeycloakAccount;
import ec.edu.mentora.idn.application.port.in.account.UserKeycloakLink;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@UseCase
public final class FindKeycloakAccounts implements FindKeycloakAccountsUseCase {
  private final KeycloakAccountDirectoryPort directory;
  private final KeycloakLinkStorePort links;

  public FindKeycloakAccounts(KeycloakAccountDirectoryPort directory, KeycloakLinkStorePort links) {
    this.directory = directory;
    this.links = links;
  }

  @Override
  public List<FoundKeycloakAccount> search(UUID institutionId, String text) {
    return directory.search(institutionId, text.strip()).stream()
        .map(
            account ->
                new FoundKeycloakAccount(
                    account, links.userOf(institutionId, account.subject()).orElse(null)))
        .toList();
  }

  @Override
  public Optional<UserKeycloakLink> linkOf(UUID institutionId, UUID userId) {
    return links
        .subjectOf(institutionId, userId)
        .map(
            subject ->
                new UserKeycloakLink(subject, directory.find(institutionId, subject).orElse(null)));
  }

  @Override
  public Optional<UUID> userNamed(UUID institutionId, String username) {
    return links.userNamed(institutionId, username);
  }
}
