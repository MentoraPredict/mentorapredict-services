package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;

/** Provisions an account for a person already registered in the institution. */
public interface CreateAccountUseCase {
  CreateAccountResult execute(UUID institutionId, UUID personId, String email);
}
