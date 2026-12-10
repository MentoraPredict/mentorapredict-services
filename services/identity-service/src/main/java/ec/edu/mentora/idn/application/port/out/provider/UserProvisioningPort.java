package ec.edu.mentora.idn.application.port.out.provider;

import ec.edu.mentora.idn.application.ServiceUnavailableException;
import ec.edu.mentora.idn.domain.access.ProviderKind.ProviderRef;
import java.util.Objects;
import java.util.UUID;

/**
 * Creates and disables users in a provider that allows it. Linking a user that already exists never
 * depends on this port.
 */
public interface UserProvisioningPort extends AccessProviderPort {

  /**
   * Creates the user, or recognises the one a previous attempt created.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  ProvisioningOutcome ensureUser(ProviderRef provider, NewUser user);

  /**
   * Whether that user of the provider is still the one of this person. It changes nothing.
   *
   * @throws ServiceUnavailableException when the provider cannot give an answer
   */
  boolean holds(ProviderRef provider, NewUser user, String externalSubject);

  /**
   * Prevents the user from signing in with this provider.
   *
   * @throws ServiceUnavailableException when the provider does not confirm it
   */
  void disableUser(ProviderRef provider, String externalSubject);

  /** A person of the institution who needs a user in a provider. The email is never printed. */
  record NewUser(UUID personId, String email) {
    public NewUser {
      Objects.requireNonNull(personId, "personId");
      Objects.requireNonNull(email, "email");
    }

    @Override
    public String toString() {
      return "NewUser[personId=" + personId + "]";
    }
  }

  /** What happened when a user was requested from a provider. */
  sealed interface ProvisioningOutcome {

    /** The provider has the user, created now or by a previous attempt. */
    record Ready(String externalSubject) implements ProvisioningOutcome {
      public Ready {
        if (externalSubject.isBlank()) {
          throw new IllegalArgumentException("A subject is required");
        }
      }
    }

    /** Another user of the provider already holds the data of this one. */
    record Conflict() implements ProvisioningOutcome {}
  }
}
