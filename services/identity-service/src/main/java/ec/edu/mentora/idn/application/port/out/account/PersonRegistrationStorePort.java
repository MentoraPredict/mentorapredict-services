package ec.edu.mentora.idn.application.port.out.account;

import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import java.util.UUID;

/** The local copy of the registrations of the people service. */
public interface PersonRegistrationStorePort {

  /** Keeps the registration unless the one already kept is as new or newer. */
  void apply(UUID institutionId, PersonRegistration registration);
}
