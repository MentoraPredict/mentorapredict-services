package ec.edu.mentora.idn.application.port.out;

import ec.edu.mentora.idn.domain.AccessMethodType;
import java.util.UUID;

/** Tells whether an institution can use an access method today. */
public interface AccessMethodAvailabilityPort {
  /** The own accounts are always available; the others need their own setup first. */
  boolean isAvailable(UUID institutionId, AccessMethodType type);
}
