package ec.edu.mentora.idn.application.access;

import ec.edu.mentora.idn.application.port.in.access.AccessProviderView;
import ec.edu.mentora.idn.application.port.in.access.ReadAccessProvidersUseCase;
import ec.edu.mentora.idn.application.port.out.access.AccessProviderStorePort;
import ec.edu.mentora.idn.application.port.out.access.ProviderAvailabilityPort;
import ec.edu.mentora.idn.domain.access.AccessProviders;
import ec.edu.mentora.platform.stereotype.UseCase;
import java.util.List;
import java.util.UUID;

/** Shows the saved providers, or the initial one, with what each institution can use. */
@UseCase
public final class ReadAccessProviders implements ReadAccessProvidersUseCase {
  private final AccessProviderStorePort store;
  private final ProviderAvailabilityPort availability;

  public ReadAccessProviders(AccessProviderStorePort store, ProviderAvailabilityPort availability) {
    this.store = store;
    this.availability = availability;
  }

  @Override
  public List<AccessProviderView> execute(UUID institutionId) {
    AccessProviders saved =
        store.find(institutionId).orElseGet(() -> AccessProviders.initial(institutionId));
    return saved.providers().stream()
        .map(
            provider ->
                new AccessProviderView(
                    provider, availability.isAvailable(institutionId, provider.kind())))
        .toList();
  }
}
