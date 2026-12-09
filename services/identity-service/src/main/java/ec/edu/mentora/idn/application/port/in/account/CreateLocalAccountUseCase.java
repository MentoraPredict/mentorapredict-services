package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.UUID;

/**
 * Gives a person already registered in the institution an account of identity-service, with a
 * temporary password.
 */
public interface CreateLocalAccountUseCase {

  /**
   * Repeating the request for a person who has not replaced the temporary password gives them a new
   * one; once they have, the request conflicts.
   */
  CreateLocalAccountResult execute(UUID institutionId, UUID personId, PersonName name);
}
