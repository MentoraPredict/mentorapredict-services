package ec.edu.mentora.idn.domain.account;

/** What happened to a request to link a user with a Keycloak account. */
public enum LinkOutcome {
  LINKED,
  USER_NOT_FOUND,
  ACCOUNT_NOT_FOUND,
  /** Another user of the institution is linked to that account. */
  ACCOUNT_IN_USE
}
