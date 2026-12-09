package ec.edu.mentora.idn.application.account;

import ec.edu.mentora.idn.application.port.in.account.ApplyPersonRegistrationUseCase;
import ec.edu.mentora.idn.application.port.out.account.PersonRegistrationStorePort;
import ec.edu.mentora.idn.domain.account.PersonRegistration;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.UUID;

/** The store discards stale revisions, so events may be repeated or arrive late. */
@UseCase
public final class ApplyPersonRegistration implements ApplyPersonRegistrationUseCase {
  private final PersonRegistrationStorePort registrations;

  public ApplyPersonRegistration(PersonRegistrationStorePort registrations) {
    this.registrations = registrations;
  }

  @Override
  public void execute(UUID institutionId, PersonRegistration registration) {
    registrations.apply(institutionId, registration);
  }
}
