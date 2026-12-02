package ec.edu.mentora.idn.infrastructure;

import ec.edu.mentora.idn.application.port.out.AccessMethodAvailabilityPort;
import ec.edu.mentora.idn.domain.AccessMethodType;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Availability taken from the settings of the installation. Federation and Active Directory need
 * their own setup (Keycloak identity providers, the directory connector); until those exist they
 * are listed here by hand. The own accounts are always available.
 */
@Component
final class ConfiguredAccessMethodAvailability implements AccessMethodAvailabilityPort {
  private final Set<AccessMethodType> available;

  ConfiguredAccessMethodAvailability(
      @Value("${mentora.access-methods.available:OWN_ACCOUNTS}")
          Collection<AccessMethodType> configured) {
    Set<AccessMethodType> methods = EnumSet.of(AccessMethodType.OWN_ACCOUNTS);
    methods.addAll(configured);
    this.available = Collections.unmodifiableSet(methods);
  }

  @Override
  public boolean isAvailable(UUID institutionId, AccessMethodType type) {
    return available.contains(type);
  }
}
