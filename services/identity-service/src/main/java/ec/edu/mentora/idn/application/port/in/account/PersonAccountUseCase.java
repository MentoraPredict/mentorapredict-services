package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.PersonName.PersonRegistration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What identity-service does with a person registered in the institution. */
public interface PersonAccountUseCase {

  /** Keeps what the people service says about a person. A revision not newer changes nothing. */
  void applyRegistration(UUID institutionId, PersonRegistration registration);

  /** Provisions an account for a person already registered in the institution. */
  CreateAccountResult createAccount(UUID institutionId, UUID personId, String email);

  /** Outcome of account provisioning and registration of pending events. */
  record CreateAccountResult(Status status, @Nullable UUID accountId) {
    public static CreateAccountResult personNotConfirmed() {
      return new CreateAccountResult(Status.PERSON_NOT_CONFIRMED, null);
    }

    public enum Status {
      CREATED,
      ALREADY_CREATED,
      PERSON_NOT_CONFIRMED,
      CONFLICT
    }
  }
}
