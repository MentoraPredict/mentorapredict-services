package ec.edu.mentora.idn.application.port.out.provider;

/** What happened when a user was requested from a provider. */
public sealed interface ProvisioningOutcome {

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
