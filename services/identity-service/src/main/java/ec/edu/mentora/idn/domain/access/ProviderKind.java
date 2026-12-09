package ec.edu.mentora.idn.domain.access;

/** The technology behind an access method. Each kind has its own adapters. */
public enum ProviderKind {
  /** The local account that identity-service keeps for emergencies. */
  LOCAL_EMERGENCY,
  /** The accounts identity-service keeps itself, with a user name and a password. */
  LOCAL,
  KEYCLOAK,
  /** An OpenID Connect provider, such as Google or Microsoft. */
  OIDC,
  SAML,
  /** The directory of an institution, reached through directory-service. */
  ACTIVE_DIRECTORY
}
