package ec.edu.mentora.idn.domain;

/** A way for the users of an institution to sign in. */
public enum AccessMethodType {
  /** Accounts that identity-service creates in Keycloak for the institution. */
  OWN_ACCOUNTS,
  /** The identity system of the institution, through OIDC or SAML. */
  FEDERATION,
  /** The Active Directory of the institution, queried over LDAPS. */
  ACTIVE_DIRECTORY
}
