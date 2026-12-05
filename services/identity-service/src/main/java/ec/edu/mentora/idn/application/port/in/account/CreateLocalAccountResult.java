package ec.edu.mentora.idn.application.port.in.account;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Outcome of giving a person a local account. Only a success carries what the person needs. */
public record CreateLocalAccountResult(Status status, @Nullable Issued issued) {

  public static CreateLocalAccountResult of(Status status) {
    return new CreateLocalAccountResult(status, null);
  }

  public enum Status {
    CREATED,
    REISSUED,
    PERSON_NOT_CONFIRMED,
    CONFLICT,
    UNAVAILABLE
  }

  /** The account and its temporary password, which cannot be read again afterwards. */
  public record Issued(UUID userId, String username, String temporaryPassword) {
    public Issued {
      Objects.requireNonNull(userId, "userId");
      Objects.requireNonNull(username, "username");
      Objects.requireNonNull(temporaryPassword, "temporaryPassword");
    }

    /** The password is a credential, so it is never printed. */
    @Override
    public String toString() {
      return "Issued[userId=" + userId + ", temporaryPassword=redacted]";
    }
  }
}
