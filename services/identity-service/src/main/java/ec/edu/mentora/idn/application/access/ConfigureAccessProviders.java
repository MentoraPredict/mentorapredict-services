package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersResult;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersResult.Status;
import ec.edu.mentora.idn.application.port.in.access.ConfigureAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.access.AccessProviderChange;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.Optional;
import java.util.UUID;

/**
 * Saves the order and the offered providers if one stays offered and every offered one can be used.
 * It only writes the settings: no account is created, changed or deleted.
 */
@UseCase
public final class ConfigureAccessProviders implements ConfigureAccessProvidersUseCase {
  private final AccessProviderStorePort store;
  private final ProviderAvailabilityPort availability;

  public ConfigureAccessProviders(
      AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public ConfigureAccessProvidersResult execute(UUID institutionId, AccessProviderChange change) {
    try {
      return new ConfigureAccessProvidersResult(
          store.inTransaction(institutionId, () -> save(institutionId, change)));
    } catch (IllegalStateException unavailable) {
      return new ConfigureAccessProvidersResult(Status.UNAVAILABLE);
    }
  }

  private Status save(UUID institutionId, AccessProviderChange change) {
    Optional<AccessProviders> arranged =
        store
            .find(institutionId)
            .orElseGet(() -> AccessProviders.initial(institutionId))
            .apply(change);
    if (arranged.isEmpty()) {
      return Status.INVALID;
    }
    AccessProviders requested = arranged.get();
    if (!requested.hasEnabledProvider()) {
      return Status.LAST_ACTIVE_PROVIDER;
    }
    boolean offersUnavailable =
        requested.providers().stream()
            .anyMatch(
                provider ->
                    provider.enabled()
                        && !availability.isAvailable(institutionId, provider.kind()));
    if (offersUnavailable) {
      return Status.PROVIDER_UNAVAILABLE;
    }
    store.save(institutionId, requested);
    return Status.SAVED;
  }
}
