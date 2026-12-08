package ec.edu.mentora.idn.application.port.out.provider;

import java.util.Objects;
import java.util.UUID;

/** A person of the institution who needs a user in a provider. The email is never printed. */
public record NewUser(UUID personId, String email) {
  public NewUser {
    Objects.requireNonNull(personId, "personId");
    Objects.requireNonNull(email, "email");
  }

  @Override
  public String toString() {
    return "NewUser[personId=" + personId + "]";
  }
}
