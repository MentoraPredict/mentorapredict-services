package ec.edu.mentora.idn.domain.account;

import org.jspecify.annotations.Nullable;

/** An account that exists in Keycloak. It is shown to the administrator and never stored. */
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
}
