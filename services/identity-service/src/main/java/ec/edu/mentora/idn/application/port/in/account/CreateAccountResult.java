package ec.edu.mentora.idn.application.port.in.account;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Outcome of account provisioning and registration of pending events. */
public record CreateAccountResult(Status status, @Nullable UUID accountId) {
  public static CreateAccountResult unavailable() {
    return new CreateAccountResult(Status.UNAVAILABLE, null);
  }

  public static CreateAccountResult personNotConfirmed() {
    return new CreateAccountResult(Status.PERSON_NOT_CONFIRMED, null);
  }

  public enum Status {
    CREATED,
    ALREADY_CREATED,
    PERSON_NOT_CONFIRMED,
    CONFLICT,
    UNAVAILABLE
  }
}
