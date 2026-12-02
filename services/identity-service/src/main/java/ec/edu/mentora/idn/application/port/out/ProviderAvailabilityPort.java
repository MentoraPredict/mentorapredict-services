package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.ProviderKind;
import java.util.UUID;

/** Tells whether an institution can use a kind of provider today. */
public interface ProviderAvailabilityPort {

  /** Keycloak is always available; the other kinds need their own setup first. */
  boolean isAvailable(UUID institutionId, ProviderKind kind);
}
