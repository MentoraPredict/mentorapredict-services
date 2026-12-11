package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.domain.access.KeycloakConnection.KeycloakCredentials;

/** The Keycloak the installation was started with, used while nothing else was saved. */
public interface InstallationKeycloakPort {
  KeycloakCredentials credentials();
}
