package ec.edu.mentora.idn.interfaces.rest.link;

import ec.edu.mentora.idn.application.port.in.account.LinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.application.port.in.account.UnlinkKeycloakAccountUseCase;
import ec.edu.mentora.idn.interfaces.rest.SignedInUser;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** The requests that link or unlink an account. */
@Component
class KeycloakAccountChanges {
  private final LinkKeycloakAccountUseCase links;
  private final UnlinkKeycloakAccountUseCase unlinks;
  private final SignedInUser user;

  KeycloakAccountChanges(
      LinkKeycloakAccountUseCase links, UnlinkKeycloakAccountUseCase unlinks, SignedInUser user) {
    this.links = links;
    this.unlinks = unlinks;
    this.user = user;
  }

  ResponseEntity<Void> link(UUID userId, String subject) {
    return LinkRefusals.answer(links.execute(user.institutionId(), userId, subject, user.id()));
  }

  ResponseEntity<Void> unlink(UUID userId) {
    return unlinks.execute(user.institutionId(), userId, user.id())
        ? ResponseEntity.noContent().build()
        : ResponseEntity.notFound().build();
  }
}
