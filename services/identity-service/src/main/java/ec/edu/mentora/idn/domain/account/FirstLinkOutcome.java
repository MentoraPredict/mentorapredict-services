package ec.edu.mentora.idn.domain.account;

/** What happened when the installation tried to link its first administrator with Keycloak. */
public enum FirstLinkOutcome {
  LINKED,
  /** There is nothing to do, now or later. */
  SETTLED,
  /** The account is not there yet; it is worth trying again. */
  PENDING
}
