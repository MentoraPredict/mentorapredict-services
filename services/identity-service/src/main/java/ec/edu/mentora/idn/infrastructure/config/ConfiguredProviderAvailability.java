package ec.edu.mentora.idn.infrastructure.config;

import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Availability taken from the settings of the installation. Until the kinds other than Keycloak
 * have their adapters, they are listed here by hand. Keycloak is always available.
 */
@Component
final class ConfiguredProviderAvailability implements ProviderAvailabilityPort {
  private final Set<ProviderKind> available;

  ConfiguredProviderAvailability(
      @Value("${mentora.access-providers.available:KEYCLOAK}")
          Collection<ProviderKind> configured) {
    Set<ProviderKind> kinds = EnumSet.of(ProviderKind.KEYCLOAK);
    kinds.addAll(configured);
    this.available = Collections.unmodifiableSet(kinds);
  }

  @Override
  public boolean isAvailable(UUID institutionId, ProviderKind kind) {
    return available.contains(kind);
  }
}
