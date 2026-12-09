package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.LinkOutcome;
import java.util.UUID;

/** Links a user with an account that already exists in Keycloak. */
public interface LinkKeycloakAccountUseCase {
  /** A different previous link is replaced and the sessions of the user end. */
  LinkOutcome execute(UUID institutionId, UUID userId, String subject, UUID authorId);
}
