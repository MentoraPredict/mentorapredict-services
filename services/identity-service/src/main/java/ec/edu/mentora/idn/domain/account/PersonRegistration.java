package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;

/** Whether a person is registered in the institution, as of one revision of that fact. */
public record PersonRegistration(UUID personId, long revision, boolean registered) {
  public PersonRegistration {
    Objects.requireNonNull(personId, "personId");
    if (revision <= 0) {
      throw new IllegalArgumentException("A revision is a positive number");
    }
  }
}
