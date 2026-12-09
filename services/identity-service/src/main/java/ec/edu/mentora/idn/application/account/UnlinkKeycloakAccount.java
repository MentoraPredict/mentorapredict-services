package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.UnlinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsResult.Status;
import ec.edu.mentora.idn.application.port.in.session.RevokeUserSessionsUseCase;
import ec.edu.mentora.idn.application.port.out.account.KeycloakLinkStorePort;
import ec.edu.mentora.idn.domain.history.HistoryRecord;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/**
 * Removes the link before ending the sessions: afterwards there is nothing to close in Keycloak, so
 * a link to an account that no longer exists there can still be removed.
 */
@UseCase
public final class UnlinkKeycloakAccount implements UnlinkKeycloakAccountUseCase {
  private final KeycloakLinkStorePort links;
  private final RevokeUserSessionsUseCase sessions;

  public UnlinkKeycloakAccount(KeycloakLinkStorePort links, RevokeUserSessionsUseCase sessions) {
    this.links = links;
    this.sessions = sessions;
  }

  @Override
  public boolean execute(UUID institutionId, UUID userId, UUID authorId) {
    links
        .subjectOf(institutionId, userId)
        .ifPresent(
            previous ->
                links.unlink(
                    institutionId,
                    userId,
                    HistoryRecord.accountUnlinked(userId, authorId, previous)));
    return sessions.execute(institutionId, userId).status() != Status.USER_NOT_FOUND;
  }
}
