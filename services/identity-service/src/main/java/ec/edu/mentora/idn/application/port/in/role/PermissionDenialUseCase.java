package ec.edu.mentora.idn.application.port.in.role;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import java.util.UUID;

/** Tells whether something was taken from the person behind a token. */
public interface PermissionDenialUseCase {

  /**
   * Whether the permission is denied to whoever a token names as its subject: the user, or the
   * account of Keycloak linked to one.
   *
   * @throws ServiceUnavailableException when the denials cannot be read
   */
  boolean isDenied(UUID institutionId, UUID subject, String permission);
}
