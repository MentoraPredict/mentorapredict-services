package ec.edu.mentora.idn.domain.access;

/** Why a Keycloak configuration cannot be used. */
public enum KeycloakProblem {
  /** The address is malformed, not https, or points inside this server. */
  ADDRESS_NOT_ALLOWED,
  /** There is no stored secret that may be sent to that address. */
  SECRET_REQUIRED,
  UNREACHABLE,
  REALM_NOT_FOUND,
  /** The realm names another public address as its issuer. */
  PUBLIC_ADDRESS_MISMATCH,
  /** The client identifier or its secret are not accepted. */
  CLIENT_REJECTED,
  /** The service account cannot manage the users of the realm. */
  MISSING_PERMISSIONS,
  /** The client does not allow signing in and coming back to this service. */
  CALLBACK_NOT_ALLOWED
}
