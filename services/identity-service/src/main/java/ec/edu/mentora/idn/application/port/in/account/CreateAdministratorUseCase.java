package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;

/** Creates an account that administers the system and belongs to no person. */
public interface CreateAdministratorUseCase {

  /**
   * The account and its temporary password. Repeating it while the password is still temporary
   * issues another one.
   */
  CreateLocalAccountResult execute(UUID institutionId, String username);
}
