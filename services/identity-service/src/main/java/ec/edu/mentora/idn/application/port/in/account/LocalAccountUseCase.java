package ec.edu.mentora.idn.application.port.in.account;

import ec.edu.mentora.idn.domain.account.PersonName;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Gives somebody an account of identity-service with a temporary password: a person already
 * registered in the institution, an administrator that belongs to no person, or the first
 * administrator with the password whoever installs the system chose.
 */
public interface LocalAccountUseCase {

  /**
   * Repeating the request for a person who has not replaced the temporary password gives them a new
   * one; once they have, the request conflicts.
   */
  CreateLocalAccountResult createForPerson(UUID institutionId, UUID personId, PersonName name);

  /**
   * The account of an administrator and its temporary password. Repeating it while the password is
   * still temporary issues another one.
   */
  CreateLocalAccountResult createAdministrator(UUID institutionId, String username);

  /**
   * Whether the account was created. An account that already has that user name is left as it is.
   * The password must be changed on the first sign-in.
   *
   * @throws IllegalArgumentException when the user name or the password cannot be used
   */
  boolean createFirstAdministrator(UUID institutionId, String username, char[] password);

  /**
   * Whether the account of the load tests was created: an administrator without a person whose
   * password is the one given and is not temporary, so that an automated run can sign in. An
   * account that already has that user name is left as it is. Only for installations with
   * fictitious data.
   *
   * @throws IllegalArgumentException when the user name or the password cannot be used
   */
  boolean createLoadTestAccount(UUID institutionId, String username, char[] password);

  /** Outcome of giving a person a local account. Only a success carries what the person needs. */
  record CreateLocalAccountResult(Status status, @Nullable Issued issued) {

    public static CreateLocalAccountResult of(Status status) {
      return new CreateLocalAccountResult(status, null);
    }

    public enum Status {
      CREATED,
      REISSUED,
      PERSON_NOT_CONFIRMED,
      CONFLICT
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
}
