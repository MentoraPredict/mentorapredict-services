package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.LinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.application.port.out.provider.KeycloakAccountDirectoryPort;
import ec.edu.mentora.idn.domain.account.LinkOutcome;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** The administrator decides the link; it is never made just because an email matches. */
@UseCase
public final class LinkKeycloakAccount implements LinkKeycloakAccountUseCase {
  private final KeycloakAccountDirectoryPort directory;
  private final KeycloakLinkStorePort links;
  private final RevokeUserSessionsUseCase sessions;

  public LinkKeycloakAccount(
      KeycloakAccountDirectoryPort directory,
      KeycloakLinkStorePort links,
      RevokeUserSessionsUseCase sessions) {
    this.directory = directory;
    this.links = links;
    this.sessions = sessions;
  }

  @Override
  public LinkOutcome execute(UUID institutionId, UUID userId, String subject, UUID authorId) {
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
            subject,
            HistoryRecord.accountLinked(userId, authorId, previous.orElse(null), account.get()));
    if (outcome == LinkOutcome.LINKED && previous.isPresent()) {
      sessions.execute(institutionId, userId);
    }
    return outcome;
  }
}
