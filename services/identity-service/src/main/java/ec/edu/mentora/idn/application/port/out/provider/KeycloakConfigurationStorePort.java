package ec.edu.mentora.idn.application.port.out.provider;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Stores the Keycloak configuration of an institution; the secret is already encrypted. */
public interface KeycloakConfigurationStorePort {
  Optional<StoredKeycloakConfiguration> find(UUID institutionId);

  void save(UUID institutionId, StoredKeycloakConfiguration configuration);

  /** Removes what was saved. */
  void discard(UUID institutionId);

  /** The identifiers Keycloak gave to the users of the institution that sign in with it. */
  Set<String> linkedSubjects(UUID institutionId);
}
