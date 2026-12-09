package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;

/** Creates the first administrator with the password whoever installs the system chose. */
public interface CreateFirstAdministratorUseCase {

  /**
   * Whether the account was created. An account that already has that user name is left as it is.
   * The password must be changed on the first sign-in.
   *
   * @throws IllegalArgumentException when the user name or the password cannot be used
   */
  boolean execute(UUID institutionId, String username, char[] password);
}
