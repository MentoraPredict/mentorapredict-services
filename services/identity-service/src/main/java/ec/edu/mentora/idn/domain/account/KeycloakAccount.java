package ec.edu.mentora.idn.domain.account;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * An account that exists in Keycloak. It is shown to the administrator. Only when it is linked with
 * a user are its user name and names kept, for the list of users.
 */
public record KeycloakAccount(
    String subject,
    String username,
    @Nullable String email,
    @Nullable String firstName,
    @Nullable String lastName) {

  /** What happened to a request to link a user with a Keycloak account. */
  public enum LinkOutcome {
    LINKED,
    USER_NOT_FOUND,
    ACCOUNT_NOT_FOUND,
    /** Another user of the institution is linked to that account. */
    ACCOUNT_IN_USE
  }

  /** What happened when the installation tried to link its first administrator with Keycloak. */
  public enum FirstLinkOutcome {
    LINKED,
    /** There is nothing to do, now or later. */
    SETTLED,
    /** The account is not there yet; it is worth trying again. */
    PENDING
  }

  /** A Keycloak account linked to an existing person in one institution. */
  public record AccountLink(UUID institutionId, UUID personId, UUID keycloakUserId) {
    public AccountLink {
      Objects.requireNonNull(institutionId, "institutionId");
      Objects.requireNonNull(personId, "personId");
      Objects.requireNonNull(keycloakUserId, "keycloakUserId");
    }
  }

  /**
   * How one access provider knows a person: the provider and the identifier it never changes, such
   * as the {@code sub} of its tokens. An email address is not one, because it can pass to someone
   * else.
   */
  public record ExternalIdentity(UUID providerId, String subject) {
    public static final int MAX_SUBJECT_LENGTH = 255;

    public ExternalIdentity {
      Objects.requireNonNull(providerId, "providerId");
      if (subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
        throw new IllegalArgumentException("Invalid external subject");
      }
    }
  }
}
