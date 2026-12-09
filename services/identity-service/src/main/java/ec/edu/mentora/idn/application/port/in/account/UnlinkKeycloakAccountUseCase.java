package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;

/** Removes the link of a user and ends the sessions of the user. */
public interface UnlinkKeycloakAccountUseCase {
  /** Whether the institution has that user. Repeating the request is safe. */
  boolean execute(UUID institutionId, UUID userId, UUID authorId);
}
