package ec.edu.mentora.idn.infrastructure.keycloak;

import java.util.UUID;

/** The Keycloak each institution uses at this moment. */
interface KeycloakConnections {
  Resolved of(UUID institutionId);

  record Resolved(KeycloakSettings settings, KeycloakPublicAddress address) {}
}
