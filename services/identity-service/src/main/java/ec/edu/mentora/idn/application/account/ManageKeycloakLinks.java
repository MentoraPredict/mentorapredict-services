package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.KeycloakLinkUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase;
import ec.edu.mentora.idn.application.port.in.session.SessionRevocationUseCase.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.account.UserIdentityStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.ExternalIdentity;
import ec.edu.mentora.idn.domain.account.KeycloakAccount.LinkOutcome;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Looks up the accounts of Keycloak and links them with users. The administrator decides the link;
 * it is never made just because an email matches, and looking an identity up never creates or links
 * a user on its own.
 */
@UseCase
public final class ManageKeycloakLinks implements KeycloakLinkUseCase {

  private static final Logger LOG = LoggerFactory.getLogger(ManageKeycloakLinks.class);
  private final KeycloakAccountDirectoryPort directory;
  private final KeycloakLinkStorePort links;
  private final UserIdentityStorePort identities;
  private final SessionRevocationUseCase sessions;

  public ManageKeycloakLinks(
      KeycloakAccountDirectoryPort directory,
      KeycloakLinkStorePort links,
      UserIdentityStorePort identities,
      SessionRevocationUseCase sessions) {
    this.directory = directory;
    this.links = links;
    this.identities = identities;
    this.sessions = sessions;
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

  @Override
  public LinkOutcome link(UUID institutionId, UUID userId, String subject, UUID authorId) {
    var account = directory.find(institutionId, subject);
    if (account.isEmpty()) {
      return LinkOutcome.ACCOUNT_NOT_FOUND;
    }
    var previous = links.subjectOf(institutionId, userId);
    if (previous.filter(subject::equals).isPresent()) {
      return LinkOutcome.LINKED;
    }
    LinkOutcome outcome =
        links.link(
            institutionId,
            userId,
            account.get(),
            HistoryRecord.accountLinked(userId, authorId, previous.orElse(null), account.get()));
    if (outcome == LinkOutcome.LINKED) {
      LOG.info("Keycloak account linked: userId={} authorId={}", userId, authorId);
      if (previous.isPresent()) {
        sessions.revoke(institutionId, userId);
      }
    }
    return outcome;
  }

  /**
   * Removes the link before ending the sessions: afterwards there is nothing to close in Keycloak,
   * so a link to an account that no longer exists there can still be removed.
   */
  @Override
  public boolean unlink(UUID institutionId, UUID userId, UUID authorId) {
    links
        .subjectOf(institutionId, userId)
        .ifPresent(
            previous -> {
              links.unlink(
                  institutionId, userId, HistoryRecord.accountUnlinked(userId, authorId, previous));
              LOG.info("Keycloak account unlinked: userId={} authorId={}", userId, authorId);
            });
    return sessions.revoke(institutionId, userId).status() != Status.USER_NOT_FOUND;
  }

  @Override
  public Optional<UUID> resolve(UUID institutionId, ExternalIdentity identity) {
    return identities.findUser(institutionId, identity);
  }
}
