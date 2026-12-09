package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.PersonRegistration;
import java.util.UUID;

/** Keeps what the people service says about a person. */
public interface ApplyPersonRegistrationUseCase {

  /** A revision that is not newer than the one kept changes nothing. */
  void execute(UUID institutionId, PersonRegistration registration);
}
